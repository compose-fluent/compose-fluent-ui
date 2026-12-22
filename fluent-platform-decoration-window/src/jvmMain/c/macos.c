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
