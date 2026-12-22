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
extern Ref NSApp;
extern Ref sel_registerName(const char *);
extern long objc_msgSend(Ref, Ref);
extern struct dispatch_queue_s _dispatch_main_q;
extern void dispatch_sync_f(void *, void *, void (*)(void *));
extern int pthread_main_np(void);

static void readAppKitDirection(void *result) {
    *(jboolean *)result = objc_msgSend(NSApp, sel_registerName("userInterfaceLayoutDirection")) == 1;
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
