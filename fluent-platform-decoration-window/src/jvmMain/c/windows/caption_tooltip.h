// Included by windows.c. Create and destroy owned popups on the AWT HWND thread.
#include "popup_composition.h"

enum { CaptionTooltipId = 1, CaptionMenuId = 2 };
enum {
    PopupLookup = 0, PopupPrepare = 1, PopupCompose = 2, PopupDark = 4,
    PopupMenu = 8, PopupFallback = 16, PopupClose = 32, PopupCanvas = 64
};
enum { PopupDraw, PopupOpacity };
// JNI result shared with PopupRaster. A draw returns a new mode only when
// the caller has to repaint the complete frame using the original renderer.
enum { PopupUnchanged = -1, PopupOpaque = 0, PopupAcrylic = 1, PopupComposition = 2 };

// Owned by the frame's window thread. Each Compose instance keeps its ID
// across HWND replacement, including a transition to the layered renderer.
struct WindowPopup {
    jlong id;
    HWND hwnd;
    BOOL menu;
    // Only application tooltips follow their owner's canvas. The caption
    // tooltip and menus keep their screen-based placement.
    POINT anchor;
    SIZE size;
    WindowPopup *next;
};

static WindowPopup *popupForWindow(Decoration *d, HWND hwnd) {
    if (!hwnd) return NULL;
    for (WindowPopup *p = d ? d->popups : NULL; p; p = p->next) {
        if (p->hwnd == hwnd) return p;
    }
    return NULL;
}

static void closePopup(Decoration *d, jlong id) {
    WindowPopup **link = &d->popups;
    while (*link && (*link)->id != id) link = &(*link)->next;
    WindowPopup *popup = *link;
    if (!popup) return;
    *link = popup->next;
    if (popup->menu && --d->menuCount == 0) menuInput(d, FALSE);
    if (popup->hwnd) DestroyWindow(popup->hwnd);
    free(popup);
}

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

static BOOL popupWorkArea(POINT point, RECT *work) {
    MONITORINFO monitor = { .cbSize = sizeof(monitor) };
    if (!GetMonitorInfoW(MonitorFromPoint(point, MONITOR_DEFAULTTONEAREST), &monitor)) return FALSE;
    *work = monitor.rcWork;
    return TRUE;
}

// Resolve the window-relative top center on the HWND thread. Even a frame
// submitted before a drag must use the canvas origin at presentation time.
static BOOL resolveTooltip(Decoration *d, WindowPopup *p, PopupFrame *f) {
    POINT a = p->anchor;
    RECT work;
    if (!ClientToScreen(d->skiaCanvas ? d->skiaCanvas : d->frame, &a) || !popupWorkArea(a, &work)) return FALSE;
    f->width = p->size.cx;
    f->height = p->size.cy;
    f->x = max(work.left, min(a.x - f->width / 2, work.right - f->width));
    LONG bottom = max(work.top, work.bottom - f->height);
    LONG above = a.y - f->height;
    if (a.y <= bottom) f->y = max(work.top, a.y);
    else if (above >= work.top) f->y = min(bottom, above);
    else f->y = a.y - bottom <= work.top - above ? bottom : work.top;
    return TRUE;
}

static BOOL positionPopup(HWND hwnd, PopupVisual *v, const PopupFrame *f, BOOL moving) {
    int pad = v ? v->margin : 0;
    UINT flags = SWP_NOACTIVATE | (moving ? SWP_NOSIZE | SWP_NOOWNERZORDER : SWP_SHOWWINDOW);
    if (IsWindowVisible(hwnd)) flags |= SWP_NOZORDER;
    int x = f->x - pad, y = f->y - pad, w = f->width + 2 * pad, h = f->height + 2 * pad;
    if (!v || !v->blurWindow) return SetWindowPos(hwnd, HWND_TOP, x, y, w, h, flags);

    // Keep the Windows 10 blur immediately behind the content. A one-line
    // reveal has no interior yet, so the blur must stay hidden.
    int edge = (int)v->edge;
    int iw = f->width - 2 * edge, ih = f->height - 2 * edge;
    HDWP batch = BeginDeferWindowPos(2);
    if (batch) batch = DeferWindowPos(batch, hwnd, HWND_TOP, x, y, w, h, flags);
    if (batch) batch = DeferWindowPos(batch, v->blurWindow, hwnd, f->x + edge, f->y + edge,
        max(0, iw), max(0, ih), moving ? flags :
            SWP_NOACTIVATE | (iw > 0 && ih > 0 ? SWP_SHOWWINDOW : SWP_HIDEWINDOW));
    return batch && EndDeferWindowPos(batch);
}

static void moveTooltips(Decoration *d) {
    if (IsIconic(d->frame)) return;
    for (WindowPopup *p = d->popups; p; p = p->next) {
        if (!p->size.cx || !p->hwnd || !IsWindowVisible(p->hwnd)) continue;
        PopupFrame f = {0};
        if (resolveTooltip(d, p, &f)) positionPopup(p->hwnd, popupVisual(p->hwnd), &f, TRUE);
    }
}

static LRESULT CALLBACK captionPopupProc(HWND hwnd, UINT msg, WPARAM wp, LPARAM lp) {
    PopupVisual *v = popupVisual(hwnd);
    if (msg == WM_DESTROY) {
        // The system can destroy owned windows before the frame is detached.
        WindowPopup *popup = popupForWindow(GetPropW(GetWindow(hwnd, GW_OWNER), property), hwnd);
        if (popup) popup->hwnd = NULL;
        SetWindowLongPtrW(hwnd, GWLP_USERDATA, 0);
        destroyPopupVisual(v);
        v = NULL;
    }
    if (v && msg == popupMessage && wp == PopupOpacity) {
        v->opacity = (BYTE)lp;
        compSetOpacity(v->root, v->opacity / 255.f);
        if (v->blurWindow) SetLayeredWindowAttributes(v->blurWindow, 0, v->opacity, LWA_ALPHA);
        return 0;
    }
    if (msg == popupMessage && wp == PopupDraw) {
        PopupFrame *f = (PopupFrame *)SetWindowLongPtrW(hwnd, 0, 0);
        HWND owner = GetWindow(hwnd, GW_OWNER);
        if (!f || IsIconic(owner)) return 0;
        BOOL full = f->top == 0 && f->bottom == f->height;
        if (full) {
            Decoration *d = GetPropW(owner, property);
            WindowPopup *p = popupForWindow(d, hwnd);
            if (!p) return 0;
            if (!p->menu && p->id != CaptionTooltipId) {
                p->anchor = (POINT){f->x, f->y};
                p->size = (SIZE){f->width, f->height};
                if (!resolveTooltip(d, p, f)) return 0;
            }
        }
        if (!v) {
            if (full) positionPopup(hwnd, NULL, f, FALSE);
            return 0;
        }
        if (FAILED(drawPopupVisual(v, f)) || (full && !positionPopup(hwnd, v, f, FALSE))) {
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
    if (msg == WM_MOUSEMOVE || msg == WM_MOUSELEAVE || msg == WM_MOUSEWHEEL ||
        msg == WM_LBUTTONDOWN || msg == WM_LBUTTONUP || msg == WM_RBUTTONDOWN || msg == WM_RBUTTONUP ||
        msg == WM_MBUTTONDOWN || msg == WM_MBUTTONUP) {
        Decoration *d = GetPropW(GetWindow(hwnd, GW_OWNER), property);
        WindowPopup *popup = popupForWindow(d, hwnd);
        if (!popup || !popup->menu || !d->callbacks) return 0;
        JNIEnv *env = environment();
        if (!env) return 0;
        jlong id = popup->id;
        int pad = v ? v->margin : 0;
        POINT pt = { GET_X_LPARAM(lp), GET_Y_LPARAM(lp) };
        int action = 0;
        if (msg == WM_MOUSEMOVE) {
            TRACKMOUSEEVENT track = {sizeof(track), TME_LEAVE, hwnd, 0};
            TrackMouseEvent(&track);
        } else if (msg == WM_MOUSEWHEEL) {
            // Wheel coordinates are screen-relative, unlike button and move events.
            if (!ScreenToClient(hwnd, &pt)) return 0;
            action = GET_WHEEL_DELTA_WPARAM(wp) > 0 ? 4 : 5;
        } else if (msg == WM_MOUSELEAVE) {
            if (!GetCursorPos(&pt) || !ScreenToClient(hwnd, &pt)) pt = (POINT){-1, -1};
            action = 3;
        } else {
            BOOL down = msg == WM_LBUTTONDOWN || msg == WM_RBUTTONDOWN || msg == WM_MBUTTONDOWN;
            BOOL middle = msg == WM_MBUTTONDOWN || msg == WM_MBUTTONUP;
            BOOL right = msg == WM_RBUTTONDOWN || msg == WM_RBUTTONUP;
            // Only the caption menu accepts both left and right clicks as commands.
            if (id == CaptionMenuId && middle) return 0;
            action = middle ? 8 : (right && id != CaptionMenuId ? 6 : 1);
            if (down) SetCapture(hwnd);
            else {
                action++;
                UINT buttons = MK_LBUTTON | MK_RBUTTON | (id == CaptionMenuId ? 0 : MK_MBUTTON);
                if (!(wp & buttons) && GetCapture() == hwnd) ReleaseCapture();
            }
        }
        (*env)->CallVoidMethod(env, d->callbacks, d->menuPointer, id, pt.x - pad, pt.y - pad, action);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
        return 0;
    }
    return DefWindowProcW(hwnd, msg, wp, lp);
}

static BOOL usesLegacyFrame(HWND owner) {
    // DWMWA_VISIBLE_FRAME_BORDER_THICKNESS is available starting with Windows 11.
    UINT thickness;
    return FAILED(DwmGetWindowAttribute(owner, 37, &thickness, sizeof(thickness)));
}

static HWND createPopup(HWND owner, BOOL menu, LPARAM options) {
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

static LRESULT dispatchPopup(Decoration *d, jlong id, LPARAM flags) {
    if (flags == PopupCanvas) return (LRESULT)(d->skiaCanvas ? d->skiaCanvas : d->frame);
    if (id <= 0) return 0;
    if (flags == PopupClose) {
        closePopup(d, id);
        return 0;
    }
    WindowPopup *p = d->popups;
    while (p && p->id != id) p = p->next;
    // Delayed opacity and draw updates must never recreate a disposed popup.
    if (flags == PopupLookup) return p ? (LRESULT)p->hwnd : 0;
    if (flags == PopupFallback) {
        if (!p || !p->hwnd || !popupVisual(p->hwnd)) return 0;
    } else {
        if (!(flags & PopupPrepare) || (flags & ~(PopupPrepare | PopupCompose | PopupDark | PopupMenu))) return 0;
        BOOL menu = !!(flags & PopupMenu);
        if ((id == CaptionTooltipId && menu) || (id == CaptionMenuId && !menu)) return 0;
        if (!p) {
            p = calloc(1, sizeof(*p));
            if (!p) return 0;
            p->id = id;
            p->menu = menu;
            p->next = d->popups;
            d->popups = p;
            if (menu && d->menuCount++ == 0) menuInput(d, TRUE);
        }
        if (p->menu != menu) return 0;
    }
    if (IsIconic(d->frame)) return 0;
    PopupVisual *v = p->hwnd ? popupVisual(p->hwnd) : NULL;
    if (v && (!(flags & PopupCompose) || v->dark != !!(flags & PopupDark) || v->dpi != GetDpiForWindow(d->frame))) {
        DestroyWindow(p->hwnd);
        p->hwnd = NULL;
    }
    if (!p->hwnd) p->hwnd = createPopup(d->frame, p->menu, flags);
    if (gpu.queue && !d->popupDeviceOwner) {
        d->popupDeviceOwner = TRUE;
        ++gpu.owners;
    }
    return (LRESULT)p->hwnd;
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

static jintArray popupScreenInfo(JNIEnv *env, POINT p, LONG originY) {
    RECT r;
    if (!popupWorkArea(p, &r)) return NULL;
    jint coords[] = {p.x, p.y, originY, r.left, r.top, r.right, r.bottom};
    jintArray result = (*env)->NewIntArray(env, ARRAYSIZE(coords));
    if (result) (*env)->SetIntArrayRegion(env, result, 0, ARRAYSIZE(coords), coords);
    return result;
}

JNIEXPORT jintArray JNICALL Java_io_github_composefluent_window_NativeWindow_tooltipScreenInfo(
    JNIEnv *env, jobject self, jlong handle) {
    HWND owner = (HWND)(intptr_t)handle;
    POINT p, origin = {0};
    if (!GetCursorPos(&p) || GetAncestor(WindowFromPoint(p), GA_ROOT) != owner ||
        !ClientToScreen(owner, &origin)) return NULL;
    return popupScreenInfo(env, p, origin.y);
}

JNIEXPORT jintArray JNICALL Java_io_github_composefluent_window_NativeWindow_popupScreenInfo(
    JNIEnv *env, jobject self, jlong handle, jint x, jint y) {
    HWND owner = (HWND)(intptr_t)handle;
    HWND canvas = (HWND)SendMessageW(owner, popupMessage, 0, PopupCanvas);
    POINT p = {x, y};
    // Account for the canvas inset used for the Windows 10 top frame.
    if (!canvas || !ClientToScreen(canvas, &p)) return NULL;
    return popupScreenInfo(env, p, p.y - y);
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_closePopup(
    JNIEnv *env, jobject self, jlong handle, jlong id) {
    SendMessageW((HWND)(intptr_t)handle, popupMessage, (WPARAM)id, PopupClose);
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_popupOpacity(
    JNIEnv *env, jobject self, jlong handle, jlong id, jint alpha) {
    HWND tip = (HWND)SendMessageW((HWND)(intptr_t)handle, popupMessage, (WPARAM)id, PopupLookup);
    if (tip && popupVisual(tip)) SendMessageW(tip, popupMessage, PopupOpacity, alpha);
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
    JNIEnv *env, jobject self, jlong handle, jlong id, jboolean darkMode, jboolean menu) {
    HIGHCONTRASTW contrast = { .cbSize = sizeof(contrast) };
    DWORD transparency = 1, size = sizeof(transparency);
    RegGetValueW(HKEY_CURRENT_USER, L"Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
        L"EnableTransparency", RRF_RT_REG_DWORD, NULL, &transparency, &size);
    BOOL enabled = transparency && !(SystemParametersInfoW(SPI_GETHIGHCONTRAST,
        sizeof(contrast), &contrast, 0) && (contrast.dwFlags & HCF_HIGHCONTRASTON));
    LPARAM flags = PopupPrepare | (menu ? PopupMenu : 0) | (darkMode ? PopupDark : 0) | (enabled ? PopupCompose : 0);
    HWND tip = (HWND)SendMessageW((HWND)(intptr_t)handle, popupMessage, (WPARAM)id, flags);
    if (!tip) return PopupOpaque;
    return popupVisual(tip) ? PopupComposition : configureFallback(tip, darkMode, enabled, menu);
}

JNIEXPORT jint JNICALL Java_io_github_composefluent_window_NativeWindow_drawPopup(
    JNIEnv *env, jobject self, jlong handle, jlong id, jint x, jint y, jint width, jint height,
    jlong pixels, jint stride, jboolean menu, jint top, jint bottom) {
    HWND owner = (HWND)(intptr_t)handle;
    if (!pixels || width <= 0 || stride % 4 || width > stride / 4 ||
        top < 0 || bottom > height || bottom <= top) return PopupUnchanged;
    HWND tip = (HWND)SendMessageW(owner, popupMessage, (WPARAM)id, PopupLookup);
    if (!tip || IsIconic(owner) || !IsWindowVisible(owner)) return PopupUnchanged;
    BOOL composition = popupVisual(tip) != NULL;
    if (composition || (!top && bottom == height)) {
        // Borrow the Skia buffer only during this synchronous AWT dispatch.
        PopupFrame frame = {x, y, width, height, stride, top, bottom, (const BYTE *)(intptr_t)pixels};
        SetWindowLongPtrW(tip, 0, (LONG_PTR)&frame);
        LRESULT result = SendMessageW(tip, popupMessage, PopupDraw, 0);
        if (composition) {
            if (result >= 0) return PopupUnchanged;
            tip = (HWND)SendMessageW(owner, popupMessage, (WPARAM)id, PopupFallback);
            if (!tip) return PopupUnchanged;
            jint mode = configureFallback(tip, frame.dark, TRUE, menu);
            SetLayeredWindowAttributes(tip, 0, frame.opacity, LWA_ALPHA);
            return mode;
        }
    }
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
