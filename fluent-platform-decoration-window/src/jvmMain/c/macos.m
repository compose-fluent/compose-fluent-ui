#include <jni.h>
#include <stdatomic.h>

// AppKit posts NSSystemColorsDidChangeNotification to the local CF center.
// No JVM calls on the AppKit thread. Each window observes its own revision.
typedef const void *Ref;
extern Ref CFNotificationCenterGetLocalCenter(void);
extern Ref CFStringCreateWithCString(Ref, const char *, unsigned int);
extern void CFRelease(Ref);
extern void CFNotificationCenterAddObserver(Ref, void *, void (*)(Ref, void *, Ref, Ref, Ref), Ref, Ref, long);
extern void CFNotificationCenterRemoveEveryObserver(Ref, void *);
static _Atomic jint revision;

// AppKit owns the traffic lights, independently of Compose's layout direction.
// Cross-compiled by Zig without the Apple SDK. Declare only the AppKit API used here.
typedef struct { double x, y, width, height; } Rect;
@interface NSObject
+ (id)alloc;
- (id)retain;
- (void)release;
- (void)dealloc;
@end
@interface NSApplication : NSObject
- (long)userInterfaceLayoutDirection;
- (id)windows;
@end
@interface NSArray : NSObject
- (unsigned long)count;
- (id)objectAtIndex:(unsigned long)index;
@end
@interface NSView : NSObject
- (id)initWithFrame:(Rect)frame;
- (Rect)frame;
- (void)setWantsLayer:(signed char)value;
- (void)setZPosition:(double)value;
- (void)setTranslatesAutoresizingMaskIntoConstraints:(signed char)value;
- (id)leftAnchor;
- (id)topAnchor;
- (id)rightAnchor;
- (id)bottomAnchor;
- (id)constraintEqualToAnchor:(id)anchor;
- (void)setActive:(signed char)value;
- (id)superview;
- (id)layer;
- (void)setOpaque:(signed char)opaque;
- (signed char)isOpaque;
- (void)addSubview:(id)view positioned:(long)order relativeTo:(id)other;
- (void)removeFromSuperview;
@end
@interface NSWindow : NSObject
- (id)contentView;
- (id)backgroundColor;
- (void)setBackgroundColor:(id)color;
- (void)setOpaque:(signed char)opaque;
- (signed char)isOpaque;
@end
@interface NSVisualEffectView : NSView
- (void)setMaterial:(long)material;
- (void)setBlendingMode:(long)mode;
- (void)setState:(long)state;
- (void)setAppearance:(id)appearance;
@end
@interface NSAppearance : NSObject
+ (id)appearanceNamed:(id)name;
@end
@interface NSColor : NSObject
+ (id)clearColor;
@end
extern id NSAppearanceNameDarkAqua, NSAppearanceNameAqua;
extern NSApplication *NSApp;
extern id objc_getAssociatedObject(id object, const void *key);
extern void objc_setAssociatedObject(id object, const void *key, id value, unsigned long policy);
extern struct dispatch_queue_s _dispatch_main_q;
extern void dispatch_sync_f(void *, void *, void (*)(void *));
extern int pthread_main_np(void);

static void readAppKitDirection(void *result) {
    *(jboolean *)result = [NSApp userInterfaceLayoutDirection] == 1;
}

JNIEXPORT jboolean JNICALL Java_io_github_composefluent_window_NativeWindow_macButtonsOnRight(
    JNIEnv *env, jobject self) {
    jboolean right = JNI_FALSE;
    if (pthread_main_np()) readAppKitDirection(&right);
    else dispatch_sync_f(&_dispatch_main_q, &right, readAppKitDirection);
    return right;
}

static void changed(Ref center, void *observer, Ref name, Ref object, Ref info) {
    atomic_fetch_add(&revision, 1);
}

JNIEXPORT jint JNICALL JNI_OnLoad(JavaVM *vm, void *reserved) {
    Ref name = CFStringCreateWithCString(NULL, "NSSystemColorsDidChangeNotification", 0x08000100);
    CFNotificationCenterAddObserver(CFNotificationCenterGetLocalCenter(), &revision, changed, name, NULL, 4);
    CFRelease(name);
    return JNI_VERSION_1_8;
}

JNIEXPORT void JNICALL JNI_OnUnload(JavaVM *vm, void *reserved) {
    CFNotificationCenterRemoveEveryObserver(CFNotificationCenterGetLocalCenter(), &revision);
}

JNIEXPORT jint JNICALL Java_io_github_composefluent_window_NativeWindow_colorRevision(JNIEnv *env, jobject self) {
    return atomic_load(&revision);
}

// Keep the effect owned by its window, even while AppKit reparents views for fullscreen.
@interface FluentWindowBackdrop : NSVisualEffectView {
@public
    id background;
    signed char windowOpaque, layerOpaque;
}
@end

@implementation FluentWindowBackdrop
// The view covers the AWT surface. Mouse input must continue to reach Compose.
- (id)hitTest:(struct { double x, y; })point { return 0; }
- (void)dealloc {
    [background release];
    [super dealloc];
}
@end

static char effectKey;
typedef struct {
    NSWindow *window;
    jboolean enabled, dark, applied;
} Backdrop;

static void updateBackdrop(void *context) {
    Backdrop *request = context;
    // The AWT peer may have been disposed while waiting for the AppKit thread.
    NSArray *windows = [NSApp windows];
    NSWindow *window = 0;
    for (unsigned long i = 0; i < [windows count]; i++) {
        if ([windows objectAtIndex:i] == request->window) {
            window = request->window;
            break;
        }
    }
    NSView *content = [window contentView];
    if (![content superview]) return;
    FluentWindowBackdrop *effect = objc_getAssociatedObject(window, &effectKey);
    if (!request->enabled) {
        if (effect) {
            [effect removeFromSuperview];
            [window setBackgroundColor:effect->background];
            [window setOpaque:effect->windowOpaque];
            [[content layer] setOpaque:effect->layerOpaque];
            objc_setAssociatedObject(window, &effectKey, 0, 0);
        }
        return;
    }
    if (!effect) {
        effect = [[FluentWindowBackdrop alloc] initWithFrame:[content frame]];
        if (!effect) return;
        [effect setWantsLayer:1];
        [effect setMaterial:7]; // NSVisualEffectMaterialSidebar
        [effect setBlendingMode:0]; // BehindWindow
        [effect setState:1]; // Active
        [effect setTranslatesAutoresizingMaskIntoConstraints:0];
        [content addSubview:effect positioned:-1 relativeTo:0];
        [[[effect leftAnchor] constraintEqualToAnchor:[content leftAnchor]] setActive:1];
        [[[effect topAnchor] constraintEqualToAnchor:[content topAnchor]] setActive:1];
        [[[effect rightAnchor] constraintEqualToAnchor:[content rightAnchor]] setActive:1];
        [[[effect bottomAnchor] constraintEqualToAnchor:[content bottomAnchor]] setActive:1];
        [[effect layer] setZPosition:-1];
        objc_setAssociatedObject(window, &effectKey, effect, 1);
        effect->background = [[window backgroundColor] retain];
        effect->windowOpaque = [window isOpaque];
        effect->layerOpaque = [[content layer] isOpaque];
        [effect release];
    }
    [effect setAppearance:[NSAppearance appearanceNamed:request->dark ? NSAppearanceNameDarkAqua : NSAppearanceNameAqua]];
    [window setOpaque:0];
    [window setBackgroundColor:[NSColor clearColor]];
    [[content layer] setOpaque:0];
    request->applied = JNI_TRUE;
}

JNIEXPORT jboolean JNICALL Java_io_github_composefluent_window_NativeWindow_setMacBackdrop(
    JNIEnv *env, jobject self, jlong handle, jboolean enabled, jboolean dark) {
    Backdrop request = { (NSWindow *)handle, enabled, dark, JNI_FALSE };
    if (pthread_main_np()) updateBackdrop(&request);
    else dispatch_sync_f(&_dispatch_main_q, &request, updateBackdrop);
    return request.applied;
}
