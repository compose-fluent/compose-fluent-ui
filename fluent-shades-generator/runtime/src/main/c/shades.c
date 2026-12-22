#include <windows.h>
#include <jni.h>

JNIEXPORT jbyteArray JNICALL
Java_io_github_composefluent_shades_WindowsShades_readAccent(JNIEnv *env, jobject self) {
    // Explorer stores seven RGBX shades followed by one unused entry.
    BYTE data[32];
    DWORD size = sizeof(data);
    LSTATUS status = RegGetValueW(
        HKEY_CURRENT_USER, L"Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\Accent",
        L"AccentPalette", RRF_RT_REG_BINARY, NULL, data, &size
    );
    if (status != ERROR_SUCCESS || size < 28) return NULL;

    jbyteArray result = (*env)->NewByteArray(env, 28);
    if (result != NULL) {
        (*env)->SetByteArrayRegion(env, result, 0, 28, (const jbyte *)data);
    }
    return result;
}
