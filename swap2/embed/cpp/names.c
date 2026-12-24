// nx2marquee's own (swap2/README.md): gives the engine's Java classes, which have names of their own in this app, the functions of the
// release's libraries, which go by the names the classes have there. Java looks a function up by its class's name; told which one it is,
// it does not look.
#include <dlfcn.h>
#include <jni.h>
#include <stdlib.h>
#include <string.h>

// bind0(type, library, prefix, names, signatures): the first name the library has no function for, or what went wrong; null when all are given
JNIEXPORT jstring JNICALL Java_dev_swap2nat_android_Swap2Embed_bind0(JNIEnv *env, jclass us, jclass type, jstring library, jstring prefix, jobjectArray names,
                                                                    jobjectArray signatures) {
    (void)us;
    const char *lib = (*env)->GetStringUTFChars(env, library, NULL), *pre = (*env)->GetStringUTFChars(env, prefix, NULL);
    void *handle = lib && pre ? dlopen(lib, RTLD_NOW) : NULL;   // it is loaded already: this is a handle on it
    jstring wrong = handle ? NULL : (*env)->NewStringUTF(env, "the library is not loaded");
    jsize n = (*env)->GetArrayLength(env, names);
    for (jsize i = 0; i < n && !wrong; i++) {
        jstring name = (*env)->GetObjectArrayElement(env, names, i), signature = (*env)->GetObjectArrayElement(env, signatures, i);
        const char *nm = (*env)->GetStringUTFChars(env, name, NULL), *sig = (*env)->GetStringUTFChars(env, signature, NULL);
        size_t room = strlen(pre) + 2 * strlen(nm) + 1;
        char *symbol = malloc(room), *at = symbol + strlen(pre);
        strcpy(symbol, pre);
        for (const char *c = nm; *c; c++) {   // JNI writes a "_" of the name as "_1"
            *at++ = *c;
            if (*c == '_') *at++ = '1';
        }
        *at = 0;
        JNINativeMethod method = {(char *)nm, (char *)sig, dlsym(handle, symbol)};
        if (!method.fnPtr || (*env)->RegisterNatives(env, type, &method, 1) != JNI_OK) {
            if ((*env)->ExceptionCheck(env)) (*env)->ExceptionClear(env);
            wrong = (*env)->NewStringUTF(env, symbol);
        }
        free(symbol);
        (*env)->ReleaseStringUTFChars(env, name, nm);
        (*env)->ReleaseStringUTFChars(env, signature, sig);
        (*env)->DeleteLocalRef(env, name);
        (*env)->DeleteLocalRef(env, signature);
    }
    if (lib) (*env)->ReleaseStringUTFChars(env, library, lib);
    if (pre) (*env)->ReleaseStringUTFChars(env, prefix, pre);
    return wrong;
}
