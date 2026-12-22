#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <windowsx.h>
#include <dwmapi.h>
#include <jni.h>

static const WCHAR property[] = L"ComposeFluent.Window";
static const WCHAR fullScreenProperty[] = L"ComposeFluent.FullScreen";
static UINT detachMessage;
static JavaVM *vm;

typedef struct {
    HWND frame;
    WNDPROC previous;
    jobject callbacks;
    jmethodID hitTest, colorsChanged, maximizeState;
    int state;
    BOOL tracking, pressed;
    LONG originalCaptionStyle;
} Decoration;

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *java, void *reserved) {
    vm = java;
    detachMessage = RegisterWindowMessageW(L"ComposeFluent.DetachWindow");
    return detachMessage ? JNI_VERSION_1_8 : JNI_ERR;
}

// AWT owns the window thread and already attaches it to the JVM.
static JNIEnv *environment(void) {
    JNIEnv *env = NULL;
    (*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_8);
    return env;
}

static int hitTest(Decoration *d, LPARAM position) {
    POINT p = { GET_X_LPARAM(position), GET_Y_LPARAM(position) };
    ScreenToClient(d->frame, &p);
    if (!IsZoomed(d->frame) && (GetWindowLongW(d->frame, GWL_STYLE) & WS_THICKFRAME)) {
        RECT bounds;
        GetClientRect(d->frame, &bounds);
        int border = GetSystemMetricsForDpi(SM_CYFRAME, GetDpiForWindow(d->frame));
        if (p.y < border) {
            if (p.x < border) return HTTOPLEFT;
            if (p.x >= bounds.right - border) return HTTOPRIGHT;
            return HTTOP;
        }
    }
    JNIEnv *env = environment();
    if (!env || !d->callbacks) return HTCLIENT;
    int hit = (*env)->CallIntMethod(env, d->callbacks, d->hitTest, p.x, p.y);
    if (!(*env)->ExceptionCheck(env)) return hit;
    (*env)->ExceptionClear(env);
    return HTCLIENT;
}

static void updateMaximize(Decoration *d, int state) {
    if (state == d->state) return;
    d->state = state;
    JNIEnv *env = environment();
    if (env) {
        (*env)->CallVoidMethod(env, d->callbacks, d->maximizeState, state);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    }
}

// Windows needs WS_SYSMENU to retrieve the standard, localized menu.
// Restore the custom style before tracking it so our caption stays visible.
static void showSystemMenu(HWND hwnd, int x, int y) {
    LONG style = GetWindowLongW(hwnd, GWL_STYLE);
    SetWindowLongW(hwnd, GWL_STYLE, style | WS_SYSMENU);
    HMENU menu = GetSystemMenu(hwnd, FALSE);
    SetWindowLongW(hwnd, GWL_STYLE, style);
    if (!menu) return;

    BOOL zoomed = IsZoomed(hwnd);
    EnableMenuItem(menu, SC_RESTORE, zoomed ? MF_ENABLED : MF_GRAYED);
    EnableMenuItem(menu, SC_MOVE, zoomed ? MF_GRAYED : MF_ENABLED);
    EnableMenuItem(menu, SC_SIZE, !zoomed && (style & WS_THICKFRAME) ? MF_ENABLED : MF_GRAYED);
    EnableMenuItem(menu, SC_MAXIMIZE, !zoomed && (style & WS_MAXIMIZEBOX) ? MF_ENABLED : MF_GRAYED);
    EnableMenuItem(menu, SC_MINIMIZE, (style & WS_MINIMIZEBOX) ? MF_ENABLED : MF_GRAYED);
    SetMenuDefaultItem(menu, (UINT)-1, FALSE);
    UINT command = TrackPopupMenu(menu, TPM_RETURNCMD | TPM_RIGHTBUTTON, x, y, 0, hwnd, NULL);
    if (command) PostMessageW(hwnd, WM_SYSCOMMAND, command, 0);
}

static LRESULT CALLBACK procedure(HWND hwnd, UINT msg, WPARAM wp, LPARAM lp) {
    Decoration *d = GetPropW(hwnd, property);
    if (!d) return DefWindowProcW(hwnd, msg, wp, lp);
    WNDPROC previous = d->previous;
    if (msg == WM_NCDESTROY || msg == detachMessage) {
        JNIEnv *env = environment();
        if (d->callbacks && env) (*env)->DeleteGlobalRef(env, d->callbacks);
        d->callbacks = NULL;
        if (hwnd == d->frame) RemovePropW(hwnd, fullScreenProperty);
        // Never remove a newer subclass installed above us.
        if ((WNDPROC)GetWindowLongPtrW(hwnd, GWLP_WNDPROC) == procedure) {
            SetWindowLongPtrW(hwnd, GWLP_WNDPROC, (LONG_PTR)previous);
            RemovePropW(hwnd, property);
            free(d);
        } else if (msg == WM_NCDESTROY) {
            RemovePropW(hwnd, property);
            free(d);
        }
        if (msg == detachMessage) return 0;
    } else if (d->callbacks) {
        if (msg == WM_NCHITTEST && GetPropW(d->frame, fullScreenProperty)) return HTCLIENT;
        if (msg == WM_NCCALCSIZE && hwnd == d->frame && GetPropW(hwnd, fullScreenProperty)) return 0;
        if (msg == WM_NCCALCSIZE && wp && hwnd == d->frame) {
            // Keep Windows' side/bottom sizing borders and maximized work area.
            RECT *client = &((NCCALCSIZE_PARAMS *)lp)->rgrc[0];
            LONG top = client->top;
            CallWindowProcW(previous, hwnd, msg, wp, lp);
            UINT dpi = GetDpiForWindow(hwnd);
            client->top = top + (IsZoomed(hwnd) ? GetSystemMetricsForDpi(SM_CYFRAME, dpi)
                + GetSystemMetricsForDpi(SM_CXPADDEDBORDER, dpi) : 0);
            return 0;
        }
        if (hwnd == d->frame && msg == WM_NCRBUTTONUP && wp == HTCAPTION) {
            showSystemMenu(hwnd, GET_X_LPARAM(lp), GET_Y_LPARAM(lp));
            return 0;
        }
        if (hwnd == d->frame && msg == WM_SYSCOMMAND && (wp & 0xfff0) == SC_KEYMENU && lp == VK_SPACE) {
            POINT point = {0, 0};
            ClientToScreen(hwnd, &point);
            showSystemMenu(hwnd, point.x, point.y);
            return 0;
        }
        if (msg == WM_NCHITTEST) {
            if (hwnd == d->frame) {
                RECT client;
                POINT point = {GET_X_LPARAM(lp), GET_Y_LPARAM(lp)};
                ScreenToClient(hwnd, &point);
                GetClientRect(hwnd, &client);
                if (!PtInRect(&client, point)) return DefWindowProcW(hwnd, msg, wp, lp);
            }
            int hit = hitTest(d, lp);
            // Let the frame handle dragging and resizing through the Skia canvas.
            if (hwnd != d->frame && hit != HTCLIENT) return HTTRANSPARENT;
            return hit;
        }
        // Snap flyouts are owned by the top-level HWND. Keep non-client hover
        // traffic there and mirror just the visual state to Compose.
        if (hwnd == d->frame && msg == WM_NCMOUSEMOVE) {
            if (wp == HTMAXBUTTON) {
                if (!d->tracking) {
                    TRACKMOUSEEVENT track = {sizeof(track), TME_LEAVE | TME_NONCLIENT, hwnd, 0};
                    d->tracking = TrackMouseEvent(&track);
                }
                updateMaximize(d, 1);
                return DefWindowProcW(hwnd, msg, wp, lp);
            }
            updateMaximize(d, 0);
        }
        if (msg == WM_NCMOUSELEAVE) {
            d->tracking = FALSE;
            if (!d->pressed) updateMaximize(d, 0);
        }
        if (msg == WM_NCLBUTTONDOWN && wp == HTMAXBUTTON) {
            SetCapture(hwnd);
            d->pressed = TRUE;
            updateMaximize(d, 2);
            return 0;
        }
        if (d->pressed && (msg == WM_MOUSEMOVE || msg == WM_LBUTTONUP)) {
            POINT p = {GET_X_LPARAM(lp), GET_Y_LPARAM(lp)};
            ClientToScreen(hwnd, &p);
            BOOL over = hitTest(d, MAKELPARAM(p.x, p.y)) == HTMAXBUTTON;
            if (msg == WM_LBUTTONUP) {
                d->pressed = FALSE;
                updateMaximize(d, 0);
                ReleaseCapture();
                if (over) PostMessageW(hwnd, WM_SYSCOMMAND, IsZoomed(hwnd) ? SC_RESTORE : SC_MAXIMIZE, 0);
            } else updateMaximize(d, over ? 2 : 0);
            return 0;
        }
        if (msg == WM_CAPTURECHANGED && d->pressed) {
            d->pressed = FALSE;
            updateMaximize(d, 0);
        }
        if (hwnd == d->frame && (msg == WM_SETTINGCHANGE || msg == WM_DWMCOLORIZATIONCOLORCHANGED)) {
            JNIEnv *env = environment();
            if (env) {
                (*env)->CallVoidMethod(env, d->callbacks, d->colorsChanged);
                if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
            }
        }
    }
    return CallWindowProcW(previous, hwnd, msg, wp, lp);
}

static BOOL CALLBACK attach(HWND hwnd, LPARAM param) {
    Decoration *source = (Decoration *)param;
    JNIEnv *env = environment();
    if (!env || GetPropW(hwnd, property)) return FALSE;
    Decoration *d = malloc(sizeof(*d));
    if (!d) return FALSE;
    *d = *source;
    d->previous = (WNDPROC)GetWindowLongPtrW(hwnd, GWLP_WNDPROC);
    d->callbacks = (*env)->NewGlobalRef(env, source->callbacks);
    if (!d->callbacks || !SetPropW(hwnd, property, d) ||
        !SetWindowLongPtrW(hwnd, GWLP_WNDPROC, (LONG_PTR)procedure)) {
        RemovePropW(hwnd, property);
        if (d->callbacks) (*env)->DeleteGlobalRef(env, d->callbacks);
        free(d);
        return FALSE;
    }
    return TRUE;
}

static BOOL CALLBACK detach(HWND hwnd, LPARAM param) {
    if (GetPropW(hwnd, property)) SendMessageW(hwnd, detachMessage, 0, 0);
    return TRUE;
}

static void refresh(HWND hwnd, int top) {
    DWORD border = top ? 0xfffffffe : 0xffffffff; // DWMWA_COLOR_NONE / DEFAULT
    DWORD backdrop = top ? 2 : 0; // DWMSBT_MAINWINDOW / AUTO
    DwmSetWindowAttribute(hwnd, 35, &border, sizeof(border));
    DwmSetWindowAttribute(hwnd, 38, &backdrop, sizeof(backdrop));
    MARGINS margins = {0, 0, top, 0};
    DwmExtendFrameIntoClientArea(hwnd, &margins);
    SetWindowPos(hwnd, NULL, 0, 0, 0, 0, SWP_FRAMECHANGED | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE);
}

JNIEXPORT jboolean JNICALL Java_io_github_composefluent_window_NativeWindow_install(
    JNIEnv *env, jobject self, jlong handle, jobject callbacks) {
    HWND hwnd = (HWND)(intptr_t)handle;
    if (!IsWindow(hwnd) || GetPropW(hwnd, property)) return JNI_FALSE;
    jclass type = (*env)->GetObjectClass(env, callbacks);
    Decoration d = { .frame = hwnd, .callbacks = callbacks,
        .hitTest = (*env)->GetMethodID(env, type, "hitTest", "(II)I"),
        .maximizeState = (*env)->GetMethodID(env, type, "maximizeState", "(I)V"),
        .colorsChanged = (*env)->GetMethodID(env, type, "colorsChanged", "()V") };
    if (!d.hitTest || !d.maximizeState || !d.colorsChanged || !attach(hwnd, (LPARAM)&d)) return JNI_FALSE;
    LONG style = GetWindowLongW(hwnd, GWL_STYLE);
    // Keep the sizing and maximize styles for Snap, suppress the native caption buttons.
    ((Decoration *)GetPropW(hwnd, property))->originalCaptionStyle = style & (WS_CAPTION | WS_SYSMENU);
    SetWindowLongW(hwnd, GWL_STYLE, (style | WS_CAPTION) & ~WS_SYSMENU);
    EnumChildWindows(hwnd, attach, (LPARAM)&d);
    refresh(hwnd, 1);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_setFullScreen(
    JNIEnv *env, jobject self, jlong handle, jboolean enabled) {
    HWND hwnd = (HWND)(intptr_t)handle;
    if (!GetPropW(hwnd, property)) return;
    if (enabled) SetPropW(hwnd, fullScreenProperty, (HANDLE)1);
    else if (!RemovePropW(hwnd, fullScreenProperty)) return;
    // Recalculate the client area without restoring a system caption over AWT fullscreen.
    SetWindowPos(hwnd, NULL, 0, 0, 0, 0, SWP_FRAMECHANGED | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE);
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_uninstall(
    JNIEnv *env, jobject self, jlong handle) {
    HWND hwnd = (HWND)(intptr_t)handle;
    Decoration *d = GetPropW(hwnd, property);
    if (!d) return;
    LONG style = GetWindowLongW(hwnd, GWL_STYLE) & ~(WS_CAPTION | WS_SYSMENU);
    SetWindowLongW(hwnd, GWL_STYLE, style | d->originalCaptionStyle);
    EnumChildWindows(hwnd, detach, 0);
    detach(hwnd, 0);
    refresh(hwnd, 0);
}

JNIEXPORT jint JNICALL Java_io_github_composefluent_window_NativeWindow_frameAccent(
    JNIEnv *env, jobject self) {
    const WCHAR *key = L"Software\\Microsoft\\Windows\\DWM";
    DWORD enabled = 0, color = 0, size = sizeof(DWORD);
    if (RegGetValueW(HKEY_CURRENT_USER, key, L"ColorPrevalence", RRF_RT_REG_DWORD, NULL, &enabled, &size)
        || !enabled || RegGetValueW(HKEY_CURRENT_USER, key, L"AccentColor", RRF_RT_REG_DWORD, NULL, &color, &size))
        return 0;
    return 0xff000000 | (GetRValue(color) << 16) | (GetGValue(color) << 8) | GetBValue(color);
}
