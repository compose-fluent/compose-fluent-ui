// Included by windows.c. Create and destroy owned popups on the AWT HWND thread.
#include "popup_composition.h"

enum { PopupPrepare = 1, PopupCompose = 2, PopupDark = 4, PopupFallback = 8 };
enum { PopupDraw, PopupOpacity };
// JNI result shared with PopupRaster. A draw returns a new mode only when
// the caller has to repaint the complete frame using the original renderer.
enum { PopupUnchanged = -1, PopupOpaque = 0, PopupAcrylic = 1, PopupComposition = 2 };

static BOOL setPopupAccent(HWND hwnd, int state, DWORD tint) {
    typedef struct { int state, flags; DWORD tint, animation; } AccentPolicy;
    typedef struct { int attribute; void *data; SIZE_T size; } AttributeData;
    typedef BOOL (WINAPI *SetAttribute)(HWND, AttributeData *);
    SetAttribute apply = (SetAttribute)GetProcAddress(GetModuleHandleW(L"user32.dll"),
        "SetWindowCompositionAttribute");
    AccentPolicy policy = {state, 0, tint, 0};
    AttributeData config = {19, &policy, sizeof(policy)}; // WCA_ACCENT_POLICY
    return apply && apply(hwnd, &config);
}

static PopupVisual *popupVisual(HWND hwnd) {
    return (PopupVisual *)GetWindowLongPtrW(hwnd, GWLP_USERDATA);
}

static BOOL positionPopup(HWND hwnd, PopupVisual *v, const PopupFrame *f) {
    int pad = v->margin;
    UINT flags = SWP_NOACTIVATE | SWP_SHOWWINDOW;
    if (IsWindowVisible(hwnd)) flags |= SWP_NOZORDER;
    int x = f->x - pad, y = f->y - pad, w = f->width + 2 * pad, h = f->height + 2 * pad;
    if (!v->blurWindow) return SetWindowPos(hwnd, HWND_TOP, x, y, w, h, flags);

    // Keep the Windows 10 blur immediately behind the content. A one-line
    // reveal has no interior yet, so the blur must stay hidden.
    int edge = (int)v->edge;
    int iw = f->width - 2 * edge, ih = f->height - 2 * edge;
    HDWP batch = BeginDeferWindowPos(2);
    if (batch) batch = DeferWindowPos(batch, hwnd, HWND_TOP, x, y, w, h, flags);
    if (batch) batch = DeferWindowPos(batch, v->blurWindow, hwnd, f->x + edge, f->y + edge,
        max(0, iw), max(0, ih), SWP_NOACTIVATE | (iw > 0 && ih > 0 ? SWP_SHOWWINDOW : SWP_HIDEWINDOW));
    return batch && EndDeferWindowPos(batch);
}

static LRESULT CALLBACK captionPopupProc(HWND hwnd, UINT msg, WPARAM wp, LPARAM lp) {
    PopupVisual *v = popupVisual(hwnd);
    if (v && msg == WM_DESTROY) {
        SetWindowLongPtrW(hwnd, GWLP_USERDATA, 0);
        destroyPopupVisual(v);
        v = NULL;
    }
    if (v && msg == tooltipMessage) {
        if (wp == PopupOpacity) {
            v->opacity = (BYTE)lp;
            compSetOpacity(v->root, v->opacity / 255.f);
            if (v->blurWindow) SetLayeredWindowAttributes(v->blurWindow, 0, v->opacity, LWA_ALPHA);
            return 0;
        }
        PopupFrame *f = (PopupFrame *)SetWindowLongPtrW(hwnd, 0, 0);
        if (!f || IsIconic(GetWindow(hwnd, GW_OWNER))) return 0;
        if (FAILED(drawPopupVisual(v, f)) ||
            (f->top == 0 && f->bottom == f->height && !positionPopup(hwnd, v, f))) {
            f->dark = v->dark;
            f->opacity = v->opacity;
            return -1;
        }
        return 1;
    }
    if (v && msg == WM_NCHITTEST) {
        POINT pt = {GET_X_LPARAM(lp), GET_Y_LPARAM(lp)};
        ScreenToClient(hwnd, &pt);
        if (pt.x < v->margin || pt.y < v->margin ||
            pt.x >= v->width + v->margin || pt.y >= v->height + v->margin) return HTTRANSPARENT;
    }
    // Keep the DWM frame for its shadow, with the entire popup as client area.
    if (msg == WM_NCCALCSIZE && (GetWindowLongW(hwnd, GWL_STYLE) & WS_THICKFRAME)) return 0;
    if (msg == WM_GETMINMAXINFO) {
        ((MINMAXINFO *)lp)->ptMinTrackSize = (POINT){1, 1};
        return 0;
    }
    if (msg == WM_NCHITTEST)
        return (GetWindowLongW(hwnd, GWL_EXSTYLE) & WS_EX_TRANSPARENT) ? HTTRANSPARENT : HTCLIENT;
    if (msg == WM_MOUSEACTIVATE) return MA_NOACTIVATE;
    if (msg == WM_MOUSEMOVE || msg == WM_MOUSELEAVE || msg == WM_LBUTTONDOWN || msg == WM_LBUTTONUP ||
        msg == WM_RBUTTONDOWN || msg == WM_RBUTTONUP || msg == WM_MOUSEWHEEL) {
        Decoration *d = GetPropW(GetWindow(hwnd, GW_OWNER), property);
        JNIEnv *env = environment();
        if (!d || !d->callbacks || !env || d->menuPopup != hwnd) return 0;
        int action = 0; // move, press, release, leave
        if (msg == WM_MOUSEMOVE) {
            TRACKMOUSEEVENT track = {sizeof(track), TME_LEAVE, hwnd, 0};
            TrackMouseEvent(&track);
        } else if (msg == WM_MOUSEWHEEL) action = GET_WHEEL_DELTA_WPARAM(wp) > 0 ? 4 : 5;
        else if (msg == WM_MOUSELEAVE) action = 3;
        else if (msg == WM_LBUTTONDOWN || msg == WM_RBUTTONDOWN) {
            SetCapture(hwnd);
            action = 1;
        } else {
            if (GetCapture() == hwnd) ReleaseCapture();
            action = 2;
        }
        int pad = v ? v->margin : 0;
        (*env)->CallVoidMethod(env, d->callbacks, d->menuPointer, GET_X_LPARAM(lp) - pad, GET_Y_LPARAM(lp) - pad, action);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        return 0;
    }
    return DefWindowProcW(hwnd, msg, wp, lp);
}

static void closeCaptionPopup(HWND *slot) {
    HWND popup = *slot;
    *slot = NULL;
    if (popup) DestroyWindow(popup);
}

static BOOL usesLegacyFrame(HWND owner) {
    // DWMWA_VISIBLE_FRAME_BORDER_THICKNESS is available starting with Windows 11.
    UINT thickness;
    return FAILED(DwmGetWindowAttribute(owner, 37, &thickness, sizeof(thickness)));
}

static HWND createCaptionPopup(HWND owner, BOOL menu, LPARAM options) {
    BOOL legacy = usesLegacyFrame(owner);
    WNDCLASSW wc = {
        .lpfnWndProc = captionPopupProc,
        .cbWndExtra = sizeof(LONG_PTR),
        .hInstance = GetModuleHandleW(NULL),
        .lpszClassName = L"ComposeFluent.CaptionPopup"
    };
    if (!RegisterClassW(&wc) && GetLastError() != ERROR_CLASS_ALREADY_EXISTS) return NULL;
    DWORD ex = WS_EX_NOACTIVATE | WS_EX_TOOLWINDOW | (menu ? 0 : WS_EX_TRANSPARENT);
    if (options & PopupCompose) {
        HWND host = CreateWindowExW(ex | WS_EX_NOREDIRECTIONBITMAP, wc.lpszClassName, NULL,
            WS_POPUP, 0, 0, 0, 0, owner, NULL, wc.hInstance, NULL);
        if (host) {
            if (!legacy) {
                DWORD square = 1; // no second DWM shadow
                DwmSetWindowAttribute(host, 33, &square, sizeof(square));
            }
            PopupVisual *visual = createPopupVisual(host, owner, menu, !!(options & PopupDark), legacy);
            if (visual && legacy) {
                // On Windows 10 a host backdrop brush can sample black even after
                // a successful accent call. Blur only the inner rectangle in a
                // non-interactive sibling, leaving the tint and border to Composition.
                HWND blur = CreateWindowExW(ex | WS_EX_TRANSPARENT | WS_EX_LAYERED,
                    wc.lpszClassName, NULL, WS_POPUP, 0, 0, 0, 0, owner, NULL, wc.hInstance, NULL);
                visual->blurWindow = blur;
                if (!blur || !setPopupAccent(blur, 4, 0x01000000) ||
                    !SetLayeredWindowAttributes(blur, 0, 255, LWA_ALPHA)) {
                    destroyPopupVisual(visual);
                    visual = NULL;
                }
            }
            if (visual) {
                SetWindowLongPtrW(host, GWLP_USERDATA, (LONG_PTR)visual);
                return host;
            }
            DestroyWindow(host);
        }
    }
    HWND popup = CreateWindowExW(ex | WS_EX_LAYERED,
        wc.lpszClassName, NULL, WS_POPUP | (legacy ? WS_THICKFRAME : 0), 0, 0, 0, 0, owner, NULL, wc.hInstance, NULL);
    if (legacy && popup) {
        MARGINS frame = {1, 1, 1, 1};
        DwmExtendFrameIntoClientArea(popup, &frame);
    }
    return popup;
}

static jstring loadCaptionString(JNIEnv *env, HMODULE module, jint id) {
    if (!module) return NULL;
    const WCHAR *value = NULL;
    int length = LoadStringW(module, id, (LPWSTR)&value, 0);
    return length ? (*env)->NewString(env, (const jchar *)value, length) : NULL;
}

JNIEXPORT jstring JNICALL Java_io_github_composefluent_window_NativeWindow_captionString(
    JNIEnv *env, jobject self, jint id) {
    return loadCaptionString(env, GetModuleHandleW(L"user32.dll"), id);
}

JNIEXPORT jstring JNICALL Java_io_github_composefluent_window_NativeWindow_xamlCaptionString(
    JNIEnv *env, jobject self, jint id) {
    HMODULE xaml = LoadLibraryExW(L"Windows.UI.Xaml.dll", NULL,
        LOAD_LIBRARY_SEARCH_SYSTEM32 | LOAD_LIBRARY_AS_DATAFILE | LOAD_LIBRARY_AS_IMAGE_RESOURCE);
    jstring label = loadCaptionString(env, xaml, id);
    if (xaml) FreeLibrary(xaml);
    return label;
}

static BOOL snapFlyoutEnabled(void) {
    DWORD snap = 1, size = sizeof(snap);
    return RegGetValueW(HKEY_CURRENT_USER, L"Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\Advanced",
        L"EnableSnapAssistFlyout", RRF_RT_REG_DWORD, NULL, &snap, &size) != ERROR_SUCCESS || snap != 0;
}

JNIEXPORT jintArray JNICALL Java_io_github_composefluent_window_NativeWindow_tooltipSettings(
    JNIEnv *env, jobject self) {
    UINT hover = 400, duration = 5;
    SystemParametersInfoW(SPI_GETMOUSEHOVERTIME, 0, &hover, 0);
    SystemParametersInfoW(SPI_GETMESSAGEDURATION, 0, &duration, 0);
    BOOL motion = TRUE;
    SystemParametersInfoW(SPI_GETCLIENTAREAANIMATION, 0, &motion, 0);
    jint values[] = { (jint)hover, (jint)duration, snapFlyoutEnabled(), motion };
    jintArray result = (*env)->NewIntArray(env, 4);
    if (result) (*env)->SetIntArrayRegion(env, result, 0, 4, values);
    return result;
}

JNIEXPORT jintArray JNICALL Java_io_github_composefluent_window_NativeWindow_tooltipScreenInfo(
    JNIEnv *env, jobject self, jlong handle) {
    HWND owner = (HWND)(intptr_t)handle;
    POINT p, origin = {0};
    MONITORINFO monitor = { .cbSize = sizeof(monitor) };
    if (!GetCursorPos(&p) || GetAncestor(WindowFromPoint(p), GA_ROOT) != owner ||
        !ClientToScreen(owner, &origin) ||
        !GetMonitorInfoW(MonitorFromPoint(p, MONITOR_DEFAULTTONEAREST), &monitor)) return NULL;
    RECT r = monitor.rcWork;
    jint coords[] = {p.x, p.y, origin.y, r.left, r.top, r.right, r.bottom};
    jintArray result = (*env)->NewIntArray(env, ARRAYSIZE(coords));
    if (result) (*env)->SetIntArrayRegion(env, result, 0, ARRAYSIZE(coords), coords);
    return result;
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_hideTooltip(
    JNIEnv *env, jobject self, jlong handle) {
    SendMessageW((HWND)(intptr_t)handle, tooltipMessage, 0, 0);
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_popupOpacity(
    JNIEnv *env, jobject self, jlong handle, jint alpha, jboolean menu) {
    HWND tip = (HWND)SendMessageW((HWND)(intptr_t)handle, tooltipMessage, menu ? 2 : 1, 0);
    if (tip && popupVisual(tip)) SendMessageW(tip, tooltipMessage, PopupOpacity, alpha);
    else if (tip) SetLayeredWindowAttributes(tip, 0, (BYTE)alpha, LWA_ALPHA);
}

static jint configureFallback(HWND tip, BOOL dark, BOOL enabled, BOOL menu) {
    // Fluent overlay (8 dp) and control (4 dp) use the corresponding system preferences.
    DWORD corner = menu ? 2 : 3; // DWMWCP_ROUND / DWMWCP_ROUNDSMALL
    DWORD border = 0xfffffffe; // DWMWA_COLOR_NONE: Compose supplies the fallback stroke.
    DwmSetWindowAttribute(tip, 20, &dark, sizeof(dark));
    DwmSetWindowAttribute(tip, 33, &corner, sizeof(corner));
    DwmSetWindowAttribute(tip, 34, &border, sizeof(border));
    // Non-activating popups can receive a solid inactive backdrop even when
    // DWMWA_SYSTEMBACKDROP_TYPE succeeds. Use the popup acrylic policy here.
    // WCA_ACCENT_POLICY uses AABBGGRR. Disable any previous blur on settings changes.
    BOOL acrylic = setPopupAccent(tip, enabled ? 4 : 0, dark ? 0xb32c2c2c : 0xc4ffffff);
    return acrylic && enabled ? PopupAcrylic : PopupOpaque;
}

JNIEXPORT jint JNICALL Java_io_github_composefluent_window_NativeWindow_preparePopup(
    JNIEnv *env, jobject self, jlong handle, jboolean darkMode, jboolean menu) {
    HIGHCONTRASTW contrast = { .cbSize = sizeof(contrast) };
    DWORD transparency = 1, size = sizeof(transparency);
    RegGetValueW(HKEY_CURRENT_USER, L"Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
        L"EnableTransparency", RRF_RT_REG_DWORD, NULL, &transparency, &size);
    BOOL enabled = transparency && !(SystemParametersInfoW(SPI_GETHIGHCONTRAST,
        sizeof(contrast), &contrast, 0) && (contrast.dwFlags & HCF_HIGHCONTRASTON));
    LPARAM flags = PopupPrepare | (darkMode ? PopupDark : 0) | (enabled ? PopupCompose : 0);
    HWND tip = (HWND)SendMessageW((HWND)(intptr_t)handle, tooltipMessage, menu ? 2 : 1, flags);
    if (!tip) return PopupOpaque;
    return popupVisual(tip) ? PopupComposition : configureFallback(tip, darkMode, enabled, menu);
}

JNIEXPORT jint JNICALL Java_io_github_composefluent_window_NativeWindow_drawPopup(
    JNIEnv *env, jobject self, jlong handle, jint x, jint y, jint width, jint height,
    jlong pixels, jint stride, jboolean menu, jint top, jint bottom) {
    HWND owner = (HWND)(intptr_t)handle;
    if (!pixels || width <= 0 || stride % 4 || width > stride / 4 ||
        top < 0 || bottom > height || bottom <= top) return PopupUnchanged;
    HWND tip = (HWND)SendMessageW(owner, tooltipMessage, menu ? 2 : 1, 0);
    if (!tip || IsIconic(owner) || !IsWindowVisible(owner)) return PopupUnchanged;
    if (popupVisual(tip)) {
        // Borrow the Skia buffer only during this synchronous AWT dispatch.
        PopupFrame frame = {x, y, width, height, stride, top, bottom, (const BYTE *)(intptr_t)pixels};
        SetWindowLongPtrW(tip, 0, (LONG_PTR)&frame);
        LRESULT result = SendMessageW(tip, tooltipMessage, PopupDraw, 0);
        if (result >= 0) return PopupUnchanged;
        tip = (HWND)SendMessageW(owner, tooltipMessage, menu ? 2 : 1, PopupFallback);
        if (!tip) return PopupUnchanged;
        jint mode = configureFallback(tip, frame.dark, TRUE, menu);
        SetLayeredWindowAttributes(tip, 0, frame.opacity, LWA_ALPHA);
        return mode;
    }
    UINT flags = SWP_NOACTIVATE | SWP_SHOWWINDOW;
    if (IsWindowVisible(tip)) flags |= SWP_NOZORDER;
    if (!top && bottom == height) SetWindowPos(tip, HWND_TOP, x, y, width, height, flags);
    HDC dc = GetDC(tip);
    if (!dc) return PopupUnchanged;
    int rows = bottom - top;
    BITMAPINFO info = { .bmiHeader = {
        .biSize = sizeof(BITMAPINFOHEADER), .biWidth = stride / 4, .biHeight = -rows,
        .biPlanes = 1, .biBitCount = 32, .biCompression = BI_RGB
    }};
    const BYTE *data = (const BYTE *)(intptr_t)pixels + (size_t)top * stride;
    SetDIBitsToDevice(dc, 0, top, width, rows, 0, 0, 0, rows, data, &info, DIB_RGB_COLORS);
    ReleaseDC(tip, dc);
    return PopupUnchanged;
}
