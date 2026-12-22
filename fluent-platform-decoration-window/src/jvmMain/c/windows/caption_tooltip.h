// Included by windows.c. Create and destroy owned popups on the AWT HWND thread.
static LRESULT CALLBACK captionPopupProc(HWND hwnd, UINT msg, WPARAM wp, LPARAM lp) {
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
        (*env)->CallVoidMethod(env, d->callbacks, d->menuPointer, GET_X_LPARAM(lp), GET_Y_LPARAM(lp), action);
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

static HWND createCaptionPopup(HWND owner, BOOL menu) {
    BOOL legacy = usesLegacyFrame(owner);
    WNDCLASSW wc = {
        .lpfnWndProc = captionPopupProc,
        .hInstance = GetModuleHandleW(NULL),
        .lpszClassName = L"ComposeFluent.CaptionPopup"
    };
    if (!RegisterClassW(&wc) && GetLastError() != ERROR_CLASS_ALREADY_EXISTS) return NULL;
    HWND popup = CreateWindowExW(WS_EX_NOACTIVATE | WS_EX_TOOLWINDOW | (menu ? 0 : WS_EX_TRANSPARENT) | WS_EX_LAYERED,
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
    if (tip) SetLayeredWindowAttributes(tip, 0, (BYTE)alpha, LWA_ALPHA);
}

JNIEXPORT jboolean JNICALL Java_io_github_composefluent_window_NativeWindow_preparePopup(
    JNIEnv *env, jobject self, jlong handle, jboolean darkMode, jboolean menu) {
    HWND tip = (HWND)SendMessageW((HWND)(intptr_t)handle, tooltipMessage, menu ? 2 : 1, TRUE);
    if (!tip) return JNI_FALSE;
    BOOL dark = darkMode;
    DWORD corner = menu ? 2 : 3; // DWMWCP_ROUND / DWMWCP_ROUNDSMALL
    DWORD border = 0xfffffffe; // DWMWA_COLOR_NONE: Compose paints the translucent flyout stroke.
    DwmSetWindowAttribute(tip, 20, &dark, sizeof(dark));
    DwmSetWindowAttribute(tip, 33, &corner, sizeof(corner));
    DwmSetWindowAttribute(tip, 34, &border, sizeof(border));
    // Non-activating popups can receive a solid inactive backdrop even when
    // DWMWA_SYSTEMBACKDROP_TYPE succeeds. Use the popup acrylic policy here.
    typedef struct { int state, flags; DWORD tint, animation; } AccentPolicy;
    typedef struct { int attribute; void *data; SIZE_T size; } AttributeData;
    typedef BOOL (WINAPI *SetAttribute)(HWND, AttributeData *);
    SetAttribute apply = (SetAttribute)GetProcAddress(GetModuleHandleW(L"user32.dll"),
        "SetWindowCompositionAttribute");
    if (!apply) return JNI_FALSE;
    HIGHCONTRASTW contrast = { .cbSize = sizeof(contrast) };
    DWORD transparency = 1, size = sizeof(transparency);
    RegGetValueW(HKEY_CURRENT_USER, L"Software\\Microsoft\\Windows\\CurrentVersion\\Themes\\Personalize",
        L"EnableTransparency", RRF_RT_REG_DWORD, NULL, &transparency, &size);
    BOOL enabled = transparency && !(SystemParametersInfoW(SPI_GETHIGHCONTRAST,
        sizeof(contrast), &contrast, 0) && (contrast.dwFlags & HCF_HIGHCONTRASTON));
    // WCA_ACCENT_POLICY uses AABBGGRR. Disable any previous blur on settings changes.
    AccentPolicy acrylic = {enabled ? 4 : 0, 0, dark ? 0xb32c2c2c : 0xc4ffffff, 0};
    AttributeData config = {19, &acrylic, sizeof(acrylic)};
    return apply(tip, &config) && enabled;
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_drawPopup(
    JNIEnv *env, jobject self, jlong handle, jint x, jint y, jint width, jint height, jintArray pixels, jboolean menu) {
    HWND owner = (HWND)(intptr_t)handle;
    if (width <= 0 || height <= 0 || (jlong)width * height != (*env)->GetArrayLength(env, pixels)) return;
    HWND tip = (HWND)SendMessageW(owner, tooltipMessage, menu ? 2 : 1, 0);
    if (!tip || IsIconic(owner) || !IsWindowVisible(owner)) return;
    UINT flags = SWP_NOACTIVATE | SWP_SHOWWINDOW;
    if (IsWindowVisible(tip)) flags |= SWP_NOZORDER;
    SetWindowPos(tip, HWND_TOP, x, y, width, height, flags);
    HDC dc = GetDC(tip);
    if (!dc) return;
    BITMAPINFO info = { .bmiHeader = {
        .biSize = sizeof(BITMAPINFOHEADER), .biWidth = width, .biHeight = -height,
        .biPlanes = 1, .biBitCount = 32, .biCompression = BI_RGB
    }};
    jint *data = (*env)->GetIntArrayElements(env, pixels, NULL);
    if (data) {
        // Compose readPixels produces straight ARGB. DWM consumes premultiplied BGRA.
        for (int i = 0; i < width * height; i++) {
            DWORD c = data[i], a = c >> 24;
            if (a != 255) data[i] = (a << 24) | (((c >> 16 & 255) * a / 255) << 16) |
                (((c >> 8 & 255) * a / 255) << 8) | ((c & 255) * a / 255);
        }
        SetDIBitsToDevice(dc, 0, 0, width, height, 0, 0, 0, height, data, &info, DIB_RGB_COLORS);
        (*env)->ReleaseIntArrayElements(env, pixels, data, JNI_ABORT);
    }
    ReleaseDC(tip, dc);
}
