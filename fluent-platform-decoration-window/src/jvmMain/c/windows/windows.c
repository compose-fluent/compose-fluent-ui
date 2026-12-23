#define WIN32_LEAN_AND_MEAN
#include <windows.h>
#include <windowsx.h>
#include <dwmapi.h>
#include <imm.h>
#include <jni.h>

static const WCHAR property[] = L"ComposeFluent.Window";
static const WCHAR fullScreenProperty[] = L"ComposeFluent.FullScreen";
static UINT detachMessage;
static UINT tooltipMessage;
static UINT menuInputMessage;
static JavaVM *vm;

enum HitRect { Caption, Controls, Minimize, Maximize, CloseButton, RectCount };
typedef struct {
    jfloat bounds[RectCount][4];
    jint revision;
    LPARAM point;
    LONG time;
    int hit;
    BOOL forwarded;
} CaptionHits;

typedef struct {
    HWND frame;
    WNDPROC previous;
    jobject callbacks;
    jmethodID hitTest, colorsChanged, buttonState, captionClick, windowMenu, menuPointer;
    jfieldID rtl, hitRevision;
    jmethodID hitGeometry;
    CaptionHits hits;
    BOOL menuOpen;
    int button, state, pressed;
    BOOL tracking, snapFlyout;
    LONG originalCaptionStyle;
    BOOL backdropActive;
    HWND skiaCanvas;
    HWND tooltip;
    HWND menuPopup;
    BOOL popupDeviceOwner;
    HWND menuFocus;
    HIMC menuInput;
    BOOL minimized;
    WINDOWPLACEMENT restore;
} Decoration;

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *java, void *reserved) {
    vm = java;
    detachMessage = RegisterWindowMessageW(L"ComposeFluent.DetachWindow");
    tooltipMessage = RegisterWindowMessageW(L"ComposeFluent.CaptionTooltip");
    menuInputMessage = RegisterWindowMessageW(L"ComposeFluent.MenuInput");
    return detachMessage && tooltipMessage && menuInputMessage ? JNI_VERSION_1_8 : JNI_ERR;
}

// AWT owns the window thread and already attaches it to the JVM.
static JNIEnv *environment(void) {
    JNIEnv *env = NULL;
    (*vm)->GetEnv(vm, (void **)&env, JNI_VERSION_1_8);
    return env;
}

static BOOL containsPoint(const jfloat r[4], POINT p) {
    return p.x >= r[0] && p.x < r[2] && p.y >= r[1] && p.y < r[3];
}

static BOOL refreshHits(JNIEnv *env, Decoration *frame) {
    CaptionHits *hits = &frame->hits;
    jint revision = (*env)->GetIntField(env, frame->callbacks, frame->hitRevision);
    if (revision == hits->revision) return TRUE;
    jfloatArray rects = (*env)->CallObjectMethod(env, frame->callbacks, frame->hitGeometry);
    if (rects) {
        (*env)->GetFloatArrayRegion(env, rects, 0, RectCount * 4, &hits->bounds[0][0]);
        (*env)->DeleteLocalRef(env, rects);
    }
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        return FALSE;
    }
    if (!rects) return FALSE;
    hits->revision = revision;
    return TRUE;
}

static int hitTest(Decoration *d, LPARAM position) {
    POINT p = { GET_X_LPARAM(position), GET_Y_LPARAM(position) };
    ScreenToClient(d->frame, &p);
    BOOL fullscreen = GetPropW(d->frame, fullScreenProperty) != NULL;
    if (!fullscreen && !IsZoomed(d->frame) &&
        (GetWindowLongW(d->frame, GWL_STYLE) & WS_THICKFRAME)) {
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
    // Resize grips are frame-relative, Compose hit regions are canvas-relative.
    Decoration *frame = GetPropW(d->frame, property);
    if (!frame || !frame->callbacks || frame->menuOpen) return HTCLIENT;
    if (frame->skiaCanvas) MapWindowPoints(d->frame, frame->skiaCanvas, &p, 1);
    // Fullscreen also observes the one-pixel edge and pointer departure.
    // Keep those transitions, custom policies and Auto hit testing in Kotlin.
    if (!fullscreen && refreshHits(env, frame)) {
        const jfloat (*bounds)[4] = frame->hits.bounds;
        if (!containsPoint(bounds[Caption], p)) return HTCLIENT;
        if (containsPoint(bounds[Minimize], p)) return HTMINBUTTON;
        if (containsPoint(bounds[Maximize], p)) return HTMAXBUTTON;
        if (containsPoint(bounds[CloseButton], p)) return HTCLOSE;
        if (containsPoint(bounds[Controls], p)) return HTCLIENT;
    }
    int hit = (*env)->CallIntMethod(env, d->callbacks, d->hitTest, p.x, p.y);
    if (!(*env)->ExceptionCheck(env)) return hit;
    (*env)->ExceptionClear(env);
    return HTCLIENT;
}

static BOOL isCaptionButton(WPARAM hit) {
    // The internal HTOBJECT action is Exit Full Screen.
    return hit == HTMINBUTTON || hit == HTMAXBUTTON || hit == HTCLOSE || hit == HTOBJECT;
}

static void updateButton(Decoration *d, int button, int state) {
    if (button == d->button && state == d->state) return;
    d->button = button;
    d->state = state;
    JNIEnv *env = environment();
    if (env) {
        (*env)->CallVoidMethod(env, d->callbacks, d->buttonState, button, state);
        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
    }
}

static const UINT windowCommands[] = {SC_RESTORE, SC_MOVE, SC_SIZE, SC_MINIMIZE, SC_MAXIMIZE, SC_CLOSE};

// A Compose popup shares the owner's HWND. Keep menu mnemonics out of IME
// composition only while the menu is open, on the AWT window thread.
static void menuInput(Decoration *d, BOOL open) {
    if (open && !d->menuInput) {
        HWND focus = GetFocus();
        if (focus && GetAncestor(focus, GA_ROOT) == d->frame) {
            d->menuFocus = focus;
            d->menuInput = ImmAssociateContext(focus, NULL);
        }
    } else if (!open && d->menuInput) {
        HWND focus = d->menuFocus;
        HIMC input = d->menuInput;
        d->menuInput = NULL;
        d->menuFocus = NULL;
        if (GetAncestor(focus, GA_ROOT) == d->frame) ImmAssociateContext(focus, input);
    }
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_menuInput(
    JNIEnv *env, jobject self, jlong handle, jboolean open) {
    SendMessageW((HWND)(intptr_t)handle, menuInputMessage, open, 0);
}

// Leave extended system menus and high contrast rendering to Windows.
static BOOL openWindowMenu(HWND hwnd, HMENU menu, int x, int y, BOOL keyboard) {
    Decoration *d = GetPropW(hwnd, property);
    HIGHCONTRASTW contrast = { .cbSize = sizeof(contrast) };
    if (!d || !d->callbacks || GetMenuItemCount(menu) != 7 || GetPropW(hwnd, fullScreenProperty) ||
        (SystemParametersInfoW(SPI_GETHIGHCONTRAST, sizeof(contrast), &contrast, 0) &&
            (contrast.dwFlags & HCF_HIGHCONTRASTON))) return FALSE;
    JNIEnv *env = environment();
    if (!env) return FALSE;
    if ((*env)->PushLocalFrame(env, 10) < 0) {
        (*env)->ExceptionClear(env);
        return FALSE;
    }
    BOOL shown = FALSE;
    int enabled = 0;
    jclass string = (*env)->FindClass(env, "java/lang/String");
    jobjectArray labels = string ? (*env)->NewObjectArray(env, ARRAYSIZE(windowCommands), string, NULL) : NULL;
    if (!labels) goto finish;
    for (int i = 0; i < ARRAYSIZE(windowCommands); ++i) {
        WCHAR text[128];
        int length = GetMenuStringW(menu, windowCommands[i], text, ARRAYSIZE(text), MF_BYCOMMAND);
        if (!length) goto finish;
        jstring label = (*env)->NewString(env, (const jchar *)text, length);
        if (!label) goto finish;
        (*env)->SetObjectArrayElement(env, labels, i, label);
        if ((*env)->ExceptionCheck(env)) goto finish;
        if (!(GetMenuState(menu, windowCommands[i], MF_BYCOMMAND) & (MF_DISABLED | MF_GRAYED)))
            enabled |= 1 << i;
    }
    POINT p = {x, y};
    MONITORINFO monitor = { .cbSize = sizeof(monitor) };
    if (!GetMonitorInfoW(MonitorFromPoint(p, MONITOR_DEFAULTTONEAREST), &monitor)) goto finish;
    RECT r = monitor.rcWork;
    jint coords[] = { x, y, r.left, r.top, r.right, r.bottom };
    jintArray bounds = (*env)->NewIntArray(env, 6);
    if (!bounds) goto finish;
    (*env)->SetIntArrayRegion(env, bounds, 0, 6, coords);
    shown = (*env)->CallBooleanMethod(env, d->callbacks, d->windowMenu, bounds, keyboard, labels, enabled);
finish:
    if ((*env)->ExceptionCheck(env)) {
        (*env)->ExceptionClear(env);
        shown = FALSE;
    }
    (*env)->PopLocalFrame(env, NULL);
    return shown;
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_windowCommand(
    JNIEnv *env, jobject self, jlong handle, jint index) {
    HWND hwnd = (HWND)(intptr_t)handle;
    if (GetPropW(hwnd, property) && (UINT)index < ARRAYSIZE(windowCommands))
        PostMessageW(hwnd, WM_SYSCOMMAND, windowCommands[index], 0);
}

// Windows needs WS_SYSMENU to retrieve the standard, localized menu.
// Restore the custom style before tracking it so our caption stays visible.
static void showSystemMenu(HWND hwnd, int x, int y, BOOL keyboard) {
    Decoration *d = GetPropW(hwnd, property);
    JNIEnv *env = environment();
    BOOL rtl = d && d->callbacks && env && (*env)->GetBooleanField(env, d->callbacks, d->rtl);
    if (keyboard && rtl) {
        RECT client;
        if (GetClientRect(hwnd, &client)) x += max(0, client.right - 1);
    }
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
    if (openWindowMenu(hwnd, menu, x, y, keyboard)) return;
    SetMenuDefaultItem(menu, (UINT)-1, FALSE);
    UINT flags = TPM_RETURNCMD | TPM_RIGHTBUTTON;
    if (rtl) flags |= TPM_LAYOUTRTL | TPM_RIGHTALIGN;
    UINT command = TrackPopupMenu(menu, flags, x, y, 0, hwnd, NULL);
    if (command) PostMessageW(hwnd, WM_SYSCOMMAND, command, 0);
}

static BOOL isCanvas(HWND hwnd) {
    WCHAR name[64];
    return GetClassNameW(hwnd, name, 64) && !lstrcmpW(name, L"SunAwtCanvas");
}

static void setCaptionFill(HWND hwnd, BOOL hidden) {
    // Suppress only the caption fill, leaving the user's accent border intact.
    DWORD color = hidden ? 0xfffffffe : 0xffffffff; // DWMWA_COLOR_NONE / DEFAULT
    DwmSetWindowAttribute(hwnd, 35, &color, sizeof(color)); // DWMWA_CAPTION_COLOR
}

// As in WinUI's CWindowChrome, leave the first physical row of the extended
// frame uncovered. Moving the top-level client rect restores the Win10 caption.
static BOOL positionCanvas(HWND frame, HWND layer, int inset) {
    RECT r;
    if (!GetClientRect(frame, &r) || r.bottom <= inset || IsIconic(frame)) return FALSE;
    POINT p = {0, inset};
    MapWindowPoints(frame, GetParent(layer), &p, 1);
    return SetWindowPos(layer, NULL, p.x, p.y, r.right, r.bottom - inset,
                        SWP_NOACTIVATE | SWP_NOZORDER);
}

// Zero the AWT backing pixel so DWM supplies the active/inactive frame color.
static void clearTopBorder(HWND frame) {
    RECT r;
    if (!GetClientRect(frame, &r)) return;
    HDC dc = GetDC(frame);
    if (dc) {
        PatBlt(dc, 0, 0, r.right, 1, BLACKNESS);
        ReleaseDC(frame, dc);
    }
}

#include "caption_tooltip.h"

static LRESULT CALLBACK procedure(HWND hwnd, UINT msg, WPARAM wp, LPARAM lp) {
    Decoration *d = GetPropW(hwnd, property);
    if (!d) return DefWindowProcW(hwnd, msg, wp, lp);
    WNDPROC previous = d->previous;
    if (msg == WM_NCDESTROY || msg == detachMessage) {
        if (hwnd == d->frame) menuInput(d, FALSE);
        if (d->menuPopup && msg == detachMessage) DestroyWindow(d->menuPopup);
        if (d->tooltip && msg == detachMessage) DestroyWindow(d->tooltip);
        if (d->popupDeviceOwner) {
            d->popupDeviceOwner = FALSE;
            if (!--gpu.owners) releasePopupDevice();
        }
        if (hwnd == d->skiaCanvas) {
            Decoration *owner = GetPropW(d->frame, property);
            if (owner && owner->skiaCanvas == hwnd) owner->skiaCanvas = NULL;
            d->skiaCanvas = NULL;
            if (msg == detachMessage) positionCanvas(d->frame, hwnd, 0);
        }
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
        if (hwnd == d->frame && msg == menuInputMessage) {
            d->menuOpen = wp != 0;
            menuInput(d, wp != 0);
            if (!wp) closeCaptionPopup(&d->menuPopup);
            return 0;
        }
        if (hwnd == d->frame && msg == tooltipMessage) {
            if (!wp) {
                closeCaptionPopup(&d->tooltip);
                return 0;
            }
            // Only preparePopup creates a window. Late animation frames must not reopen it.
            HWND *slot = wp == 2 ? &d->menuPopup : &d->tooltip;
            if (lp == PopupFallback && (!*slot || IsIconic(hwnd))) return 0;
            if (lp && !IsIconic(hwnd)) {
                PopupVisual *v = *slot ? popupVisual(*slot) : NULL;
                if (v && (!(lp & PopupCompose) || v->dark != !!(lp & PopupDark))) closeCaptionPopup(slot);
                if (!*slot) *slot = createCaptionPopup(hwnd, wp == 2, lp);
                if (gpu.queue && !d->popupDeviceOwner) {
                    d->popupDeviceOwner = TRUE;
                    ++gpu.owners;
                }
            }
            return (LRESULT)*slot;
        }
        // A minimized owner can restore a visible owned popup without a mouse-leave event.
        if (hwnd == d->frame && d->tooltip && (msg == WM_SIZE || msg == WM_MOVE ||
            (msg == WM_SHOWWINDOW && !wp) || (msg == WM_ACTIVATE && LOWORD(wp) == WA_INACTIVE))) {
            closeCaptionPopup(&d->tooltip);
        }
        if (hwnd == d->frame && msg == WM_SIZE) {
            BOOL restoring = d->minimized && wp == SIZE_RESTORED;
            d->minimized = wp == SIZE_MINIMIZED;
            if (restoring && d->skiaCanvas) {
                // Minimized AWT layouts bypass the canvas position constraint.
                LRESULT result = CallWindowProcW(previous, hwnd, msg, wp, lp);
                if (GetPropW(hwnd, property) == d && d->skiaCanvas) {
                    positionCanvas(hwnd, d->skiaCanvas, 1);
                    clearTopBorder(hwnd);
                }
                return result;
            }
        }
        // AWT may lay out the heavyweight canvas again on every resize.
        if (hwnd == d->skiaCanvas && msg == WM_WINDOWPOSCHANGING) {
            WINDOWPOS *pos = (WINDOWPOS *)lp;
            RECT r;
            if (!IsIconic(d->frame) && GetClientRect(d->frame, &r) && r.bottom > 1) {
                if (!(pos->flags & SWP_NOSIZE)) pos->cy = r.bottom - 1;
                if (!(pos->flags & SWP_NOMOVE)) {
                    POINT p = {0, 1};
                    MapWindowPoints(d->frame, GetParent(hwnd), &p, 1);
                    pos->y = p.y;
                }
            }
        }
        if (hwnd == d->frame && d->skiaCanvas && (msg == WM_PAINT || msg == WM_ERASEBKGND)) {
            LRESULT result = CallWindowProcW(previous, hwnd, msg, wp, lp);
            if (GetPropW(hwnd, property) == d && d->skiaCanvas) clearTopBorder(hwnd);
            return result;
        }
        if (msg == WM_ERASEBKGND) {
            Decoration *frame = GetPropW(d->frame, property);
            if (frame && frame->backdropActive && (hwnd == d->frame || isCanvas(hwnd))) {
                // A zero GDI pixel leaves the DWM material visible under DirectComposition.
                RECT r;
                GetClientRect(hwnd, &r);
                PatBlt((HDC)wp, 0, 0, r.right, r.bottom, BLACKNESS);
                return 1;
            }
        }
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
            showSystemMenu(hwnd, GET_X_LPARAM(lp), GET_Y_LPARAM(lp), FALSE);
            return 0;
        }
        if ((hwnd == d->frame && msg == WM_SYSCOMMAND && (wp & 0xfff0) == SC_KEYMENU && lp == VK_SPACE) ||
            (msg == WM_SYSKEYDOWN && wp == VK_SPACE && (lp & (1L << 29)))) {
            POINT point = {0, 0};
            ClientToScreen(d->frame, &point);
            showSystemMenu(d->frame, point.x, point.y, TRUE);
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
            Decoration *frame = hwnd == d->frame ? d : GetPropW(d->frame, property);
            if (!frame) return HTCLIENT;
            CaptionHits *hits = &frame->hits;
            // The canvas and frame see the same mouse message after HTTRANSPARENT.
            // Consume that answer once. Never cache an Auto result across input events.
            LONG time = GetMessageTime();
            BOOL reuse = hwnd == d->frame && hits->forwarded && hits->point == lp && hits->time == time;
            hits->forwarded = FALSE;
            int hit = reuse ? hits->hit : hitTest(d, lp);
            hits->point = lp;
            hits->time = time;
            hits->hit = hit;
            if (hwnd != d->frame && hit != HTCLIENT) {
                hits->forwarded = TRUE;
                return HTTRANSPARENT;
            }
            // Standard caption hit codes also start the system's classic tooltip.
            // Expose only the one the shell needs to open Snap Layouts.
            if (isCaptionButton(hit) && !(hit == HTMAXBUTTON && d->snapFlyout)) return HTOBJECT;
            return hit;
        }
        // Resolve the actual button behind the generic non-client hit before
        // hover or capture. Keep the original action through button release.
        if (hwnd == d->frame && wp == HTOBJECT &&
            (msg == WM_NCMOUSEMOVE || msg == WM_NCLBUTTONDOWN || msg == WM_NCLBUTTONDBLCLK)) {
            int button = msg == WM_NCMOUSEMOVE && d->hits.point == lp && d->hits.time == GetMessageTime()
                ? d->hits.hit : hitTest(d, lp);
            if (!isCaptionButton(button)) return 0;
            wp = button;
        }
        if (hwnd == d->frame && msg == WM_NCMOUSEMOVE) {
            if (isCaptionButton(wp)) {
                if (!d->tracking) {
                    TRACKMOUSEEVENT track = {sizeof(track), TME_LEAVE | TME_NONCLIENT, hwnd, 0};
                    d->tracking = TrackMouseEvent(&track);
                }
                updateButton(d, (int)wp, 1);
                return 0;
            }
            updateButton(d, 0, 0);
        }
        if (msg == WM_NCMOUSELEAVE) {
            d->tracking = FALSE;
            if (!d->pressed) updateButton(d, 0, 0);
        }
        if ((msg == WM_NCLBUTTONDOWN || msg == WM_NCLBUTTONDBLCLK) && isCaptionButton(wp)) {
            SetCapture(hwnd);
            d->pressed = (int)wp;
            updateButton(d, d->pressed, 2);
            return 0;
        }
        if (d->pressed && (msg == WM_MOUSEMOVE || msg == WM_LBUTTONUP)) {
            POINT p = {GET_X_LPARAM(lp), GET_Y_LPARAM(lp)};
            ClientToScreen(hwnd, &p);
            int button = d->pressed;
            BOOL over = hitTest(d, MAKELPARAM(p.x, p.y)) == button;
            if (msg == WM_LBUTTONUP) {
                d->pressed = 0;
                updateButton(d, 0, 0);
                ReleaseCapture();
                if (over && (button == HTCLOSE || button == HTOBJECT)) {
                    JNIEnv *env = environment();
                    if (env) {
                        (*env)->CallVoidMethod(env, d->callbacks, d->captionClick, button);
                        if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
                    }
                } else if (over) {
                    UINT command = button == HTMINBUTTON ? SC_MINIMIZE : (IsZoomed(hwnd) ? SC_RESTORE : SC_MAXIMIZE);
                    PostMessageW(hwnd, WM_SYSCOMMAND, command, 0);
                }
            } else updateButton(d, button, over ? 2 : 0);
            return 0;
        }
        if (msg == WM_CAPTURECHANGED && d->pressed) {
            d->pressed = 0;
            updateButton(d, 0, 0);
        }
        BOOL colorsChanged = msg == WM_SETTINGCHANGE || msg == WM_DWMCOLORIZATIONCOLORCHANGED;
        if (hwnd == d->frame && colorsChanged) {
            if (msg == WM_SETTINGCHANGE) d->snapFlyout = !usesLegacyFrame(hwnd) && snapFlyoutEnabled();
            JNIEnv *env = environment();
            if (env) {
                (*env)->CallVoidMethod(env, d->callbacks, d->colorsChanged);
                if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
            }
        }
        // The default procedure can restore the accent strip on activation or a theme change.
        if (hwnd == d->frame && (colorsChanged || msg == WM_THEMECHANGED || msg == WM_NCACTIVATE)) {
            LRESULT result = CallWindowProcW(previous, hwnd, msg, wp, lp);
            if (GetPropW(hwnd, property) == d) {
                if (d->skiaCanvas) clearTopBorder(hwnd);
                if (msg != WM_NCACTIVATE || wp) setCaptionFill(hwnd, TRUE);
            }
            return result;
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
    DWORD backdrop = top ? 1 : 0; // DWMSBT_NONE / AUTO
    DwmSetWindowAttribute(hwnd, 38, &backdrop, sizeof(backdrop));
    if (!top) {
        BOOL dark = FALSE;
        DwmSetWindowAttribute(hwnd, 20, &dark, sizeof(dark));
    }
    MARGINS margins = {0, 0, top, 0};
    DwmExtendFrameIntoClientArea(hwnd, &margins);
    setCaptionFill(hwnd, top != 0);
    SetWindowPos(hwnd, NULL, 0, 0, 0, 0, SWP_FRAMECHANGED | SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_NOACTIVATE);
}

JNIEXPORT jboolean JNICALL Java_io_github_composefluent_window_NativeWindow_setBackdrop(
    JNIEnv *env, jobject self, jlong handle, jint type, jboolean darkMode) {
    HWND hwnd = (HWND)(intptr_t)handle;
    Decoration *d = GetPropW(hwnd, property);
    if (!d) return JNI_FALSE;
    BOOL dark = darkMode;
    DwmSetWindowAttribute(hwnd, 20, &dark, sizeof(dark)); // DWMWA_USE_IMMERSIVE_DARK_MODE
    DWORD backdrop = type;
    MARGINS glass = {-1, -1, -1, -1};
    if (type != 1 && SUCCEEDED(DwmSetWindowAttribute(hwnd, 38, &backdrop, sizeof(backdrop))) &&
        SUCCEEDED(DwmExtendFrameIntoClientArea(hwnd, &glass))) {
        d->backdropActive = TRUE;
        setCaptionFill(hwnd, TRUE);
        return JNI_TRUE;
    }
    d->backdropActive = FALSE;
    backdrop = 1;
    DwmSetWindowAttribute(hwnd, 38, &backdrop, sizeof(backdrop));
    MARGINS caption = {0, 0, 1, 0};
    DwmExtendFrameIntoClientArea(hwnd, &caption);
    setCaptionFill(hwnd, TRUE);
    return JNI_FALSE;
}

JNIEXPORT jboolean JNICALL Java_io_github_composefluent_window_NativeWindow_needsTopBorder(
    JNIEnv *env, jobject self, jlong handle) {
    return usesLegacyFrame((HWND)(intptr_t)handle);
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_hideCaptionFill(
    JNIEnv *env, jobject self, jlong handle) {
    HWND frame = (HWND)(intptr_t)handle;
    if (GetPropW(frame, property)) setCaptionFill(frame, TRUE);
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_clearFrameRow(
    JNIEnv *env, jobject self, jlong handle) {
    HWND frame = (HWND)(intptr_t)handle;
    if (!IsIconic(frame) && !IsZoomed(frame) && GetPropW(frame, property)) clearTopBorder(frame);
}

JNIEXPORT jint JNICALL Java_io_github_composefluent_window_NativeWindow_setCanvasInset(
    JNIEnv *env, jobject self, jlong handle, jlong canvas, jboolean enabled) {
    HWND frame = (HWND)(intptr_t)handle, layer = (HWND)(intptr_t)canvas;
    Decoration *d = GetPropW(layer, property);
    Decoration *owner = GetPropW(frame, property);
    if (!owner || !d || d->frame != frame || !isCanvas(layer)) return -1;
    owner->skiaCanvas = d->skiaCanvas = enabled ? layer : NULL;
    if (!positionCanvas(frame, layer, enabled ? 1 : 0)) return -1;
    POINT origin = {0};
    if (enabled) clearTopBorder(frame);
    MapWindowPoints(layer, frame, &origin, 1);
    RECT outer, inner;
    if (!GetClientRect(frame, &outer) || !GetClientRect(layer, &inner) ||
        origin.y + inner.bottom != outer.bottom || inner.right != outer.right) return -1;
    return origin.y;
}

JNIEXPORT jboolean JNICALL Java_io_github_composefluent_window_NativeWindow_install(
    JNIEnv *env, jobject self, jlong handle, jobject callbacks) {
    HWND hwnd = (HWND)(intptr_t)handle;
    if (!IsWindow(hwnd) || GetPropW(hwnd, property)) return JNI_FALSE;
    jclass type = (*env)->GetObjectClass(env, callbacks);
    Decoration d = { .frame = hwnd, .callbacks = callbacks,
        .snapFlyout = !usesLegacyFrame(hwnd) && snapFlyoutEnabled(),
        .hitTest = (*env)->GetMethodID(env, type, "hitTest", "(II)I"),
        .hitRevision = (*env)->GetFieldID(env, type, "hitRevision", "I"),
        .hitGeometry = (*env)->GetMethodID(env, type, "hitGeometry", "()[F"),
        .rtl = (*env)->GetFieldID(env, type, "rtl", "Z"),
        .buttonState = (*env)->GetMethodID(env, type, "buttonState", "(II)V"),
        .captionClick = (*env)->GetMethodID(env, type, "captionClick", "(I)V"),
        .windowMenu = (*env)->GetMethodID(env, type, "windowMenu", "([IZ[Ljava/lang/String;I)Z"),
        .menuPointer = (*env)->GetMethodID(env, type, "menuPointer", "(III)V"),
        .colorsChanged = (*env)->GetMethodID(env, type, "colorsChanged", "()V") };
    if (!d.rtl || !d.hitTest || !d.hitRevision || !d.hitGeometry ||
        !d.buttonState || !d.captionClick || !d.windowMenu || !d.menuPointer ||
        !d.colorsChanged || !attach(hwnd, (LPARAM)&d)) return JNI_FALSE;
    LONG style = GetWindowLongW(hwnd, GWL_STYLE);
    // Keep the sizing and maximize styles for Snap, suppress the native caption buttons.
    ((Decoration *)GetPropW(hwnd, property))->originalCaptionStyle = style & (WS_CAPTION | WS_SYSMENU);
    SetWindowLongW(hwnd, GWL_STYLE, (style | WS_CAPTION) & ~WS_SYSMENU);
    EnumChildWindows(hwnd, attach, (LPARAM)&d);
    refresh(hwnd, 1);
    return JNI_TRUE;
}

static void setFullScreen(HWND hwnd, Decoration *d, BOOL enabled, BOOL manageBounds) {
    UINT flags = SWP_FRAMECHANGED | SWP_NOZORDER | SWP_NOACTIVATE;
    if (enabled) {
        if (GetPropW(hwnd, fullScreenProperty)) return;
        MONITORINFO monitor = { .cbSize = sizeof(monitor) };
        if (manageBounds) {
            d->restore.length = sizeof(WINDOWPLACEMENT);
            if (!GetWindowPlacement(hwnd, &d->restore) ||
                !GetMonitorInfoW(MonitorFromWindow(hwnd, MONITOR_DEFAULTTONEAREST), &monitor)) return;
        }
        if (!SetPropW(hwnd, fullScreenProperty, (HANDLE)1)) return;
        if (manageBounds) {
            // Keep the same DWM-composited HWND. AWT exclusive fullscreen bypasses the backdrop.
            // A zoomed frame is constrained to the work area, which excludes the taskbar.
            if (IsZoomed(hwnd)) ShowWindow(hwnd, SW_RESTORE);
            RECT r = monitor.rcMonitor;
            SetWindowPos(hwnd, NULL, r.left, r.top, r.right - r.left, r.bottom - r.top, flags);
            return;
        }
    } else {
        if (!RemovePropW(hwnd, fullScreenProperty)) return;
        if (d->restore.length) {
            if (!IsWindowVisible(hwnd)) d->restore.showCmd = SW_HIDE;
            SetWindowPlacement(hwnd, &d->restore);
            d->restore.length = 0;
        }
    }
    SetWindowPos(hwnd, NULL, 0, 0, 0, 0, flags | SWP_NOMOVE | SWP_NOSIZE);
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_setFullScreen(
    JNIEnv *env, jobject self, jlong handle, jboolean enabled, jboolean manageBounds) {
    HWND hwnd = (HWND)(intptr_t)handle;
    Decoration *d = GetPropW(hwnd, property);
    if (d) setFullScreen(hwnd, d, enabled, manageBounds);
}

JNIEXPORT void JNICALL Java_io_github_composefluent_window_NativeWindow_uninstall(
    JNIEnv *env, jobject self, jlong handle) {
    HWND hwnd = (HWND)(intptr_t)handle;
    Decoration *d = GetPropW(hwnd, property);
    if (!d) return;
    setFullScreen(hwnd, d, FALSE, FALSE);
    d->backdropActive = FALSE;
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
