#include <fcntl.h>
#include <jni.h>
#include <sched.h>
#include <stdlib.h>
#include <sys/mount.h>
#include <sys/stat.h>
#include <sys/wait.h>
#include <unistd.h>

#include <string>

#include "logging.h"

// Lightweight RAII wrapper to prevent FD leaks
struct UniqueFd {
    int fd;
    explicit UniqueFd(int fd) : fd(fd) {}
    ~UniqueFd() {
        if (fd >= 0) close(fd);
    }
    operator int() const { return fd; }
};

// Peels off every layer of our own wrapper that is stacked on `target`, stopping at the first one
// that is not ours. A daemon that was replaced without being stopped leaves several layers behind,
// and removing only the top one would leave the wrapper running on every dex2oat invocation.
static void detach_wrapper(const char *target, const char *wrapper) {
    struct stat w;
    if (!target || wrapper[0] == '\0' || stat(wrapper, &w) != 0) return;
    for (int i = 0; i < 8; i++) {
        struct stat t;
        if (stat(target, &t) != 0 || t.st_dev != w.st_dev || t.st_ino != w.st_ino) return;
        if (umount2(target, MNT_DETACH) != 0) {
            PLOGE("detach dex2oat wrapper");
            return;
        }
    }
}

extern "C" JNIEXPORT void JNICALL Java_org_matrix_vector_daemon_env_Dex2OatServer_doMountNative(
    JNIEnv *env, jobject, jboolean enabled, jstring r32, jstring d32, jstring r64, jstring d64) {
    char dex2oat32[PATH_MAX] = {}, dex2oat64[PATH_MAX] = {};
    if (realpath("bin/dex2oat32", dex2oat32) == nullptr) {
        PLOGE("resolve realpath for bin/dex2oat32");
    }
    if (realpath("bin/dex2oat64", dex2oat64) == nullptr) {
        PLOGE("resolve realpath for bin/dex2oat64");
    }

    const char *r32p = r32 ? env->GetStringUTFChars(r32, nullptr) : nullptr;
    const char *d32p = d32 ? env->GetStringUTFChars(d32, nullptr) : nullptr;
    const char *r64p = r64 ? env->GetStringUTFChars(r64, nullptr) : nullptr;
    const char *d64p = d64 ? env->GetStringUTFChars(d64, nullptr) : nullptr;

    pid_t pid = fork();
    if (pid > 0) {  // Parent process
        waitpid(pid, nullptr, 0);

        // Safely release JNI strings in the parent
        if (r32p) env->ReleaseStringUTFChars(r32, r32p);
        if (d32p) env->ReleaseStringUTFChars(d32, d32p);
        if (r64p) env->ReleaseStringUTFChars(r64, r64p);
        if (d64p) env->ReleaseStringUTFChars(d64, d64p);
    } else if (pid == 0) {  // Child process
        UniqueFd ns(open("/proc/1/ns/mnt", O_RDONLY));
        if (ns >= 0) {
            setns(ns, CLONE_NEWNS);
        }

        if (enabled) {
            LOGI("Enable dex2oat wrapper");
            if (r32p) {
                mount(dex2oat32, r32p, nullptr, MS_BIND, nullptr);
                mount(nullptr, r32p, nullptr, MS_BIND | MS_REMOUNT | MS_RDONLY, nullptr);
            }
            if (d32p) {
                mount(dex2oat32, d32p, nullptr, MS_BIND, nullptr);
                mount(nullptr, d32p, nullptr, MS_BIND | MS_REMOUNT | MS_RDONLY, nullptr);
            }
            if (r64p) {
                mount(dex2oat64, r64p, nullptr, MS_BIND, nullptr);
                mount(nullptr, r64p, nullptr, MS_BIND | MS_REMOUNT | MS_RDONLY, nullptr);
            }
            if (d64p) {
                mount(dex2oat64, d64p, nullptr, MS_BIND, nullptr);
                mount(nullptr, d64p, nullptr, MS_BIND | MS_REMOUNT | MS_RDONLY, nullptr);
            }
        } else {
            LOGI("Disable dex2oat wrapper");
            detach_wrapper(r32p, dex2oat32);
            detach_wrapper(d32p, dex2oat32);
            detach_wrapper(r64p, dex2oat64);
            detach_wrapper(d64p, dex2oat64);
        }

        // The dalvik.vm.dex2oat-flags property fallback is a separate, failure-only path (see
        // enableDex2OatPropertyFallbackNative/disableDex2OatPropertyFallbackNative below): toggling
        // it here on every single mount/unmount, including transient ones made while probing SELinux
        // state, used to churn the property area for no benefit.
        _exit(0);
    }
}

// Engages the dalvik.vm.dex2oat-flags fallback. Only called once the wrapper mount itself is
// confirmed unusable -- never on an ordinary disable -- so this never races the mount toggle above.
extern "C" JNIEXPORT jboolean JNICALL
Java_org_matrix_vector_daemon_env_Dex2OatServer_enableDex2OatPropertyFallbackNative(JNIEnv *, jobject) {
    pid_t pid = fork();
    if (pid < 0) {
        PLOGE("fork for dex2oat-flags fallback");
        return false;
    }
    if (pid == 0) {
        execlp("resetprop", "resetprop", "dalvik.vm.dex2oat-flags", "--inline-max-code-units=0",
               nullptr);
        PLOGE("Failed to resetprop dalvik.vm.dex2oat-flags");
        _exit(1);
    }
    int status = 0;
    waitpid(pid, &status, 0);
    return WIFEXITED(status) && WEXITSTATUS(status) == 0;
}

// Reverts the fallback once the wrapper mount is confirmed working again.
extern "C" JNIEXPORT jboolean JNICALL
Java_org_matrix_vector_daemon_env_Dex2OatServer_disableDex2OatPropertyFallbackNative(JNIEnv *,
                                                                                     jobject) {
    pid_t pid = fork();
    if (pid < 0) {
        PLOGE("fork to clear dex2oat-flags fallback");
        return false;
    }
    if (pid == 0) {
        execlp("resetprop", "resetprop", "--delete", "dalvik.vm.dex2oat-flags", nullptr);
        PLOGE("Failed to delete dalvik.vm.dex2oat-flags");
        _exit(1);
    }
    int status = 0;
    waitpid(pid, &status, 0);
    return WIFEXITED(status) && WEXITSTATUS(status) == 0;
}

static int setsockcreatecon_raw(const char *context) {
    std::string path = "/proc/self/task/" + std::to_string(gettid()) + "/attr/sockcreate";
    UniqueFd fd(open(path.c_str(), O_RDWR | O_CLOEXEC));
    if (fd < 0) return -1;

    int ret;
    if (context) {
        do {
            ret = write(fd, context, strlen(context) + 1);
        } while (ret < 0 && errno == EINTR);
    } else {
        do {
            ret = write(fd, nullptr, 0);  // clear
        } while (ret < 0 && errno == EINTR);
    }
    return ret < 0 ? -1 : 0;
}

extern "C" JNIEXPORT jboolean JNICALL
Java_org_matrix_vector_daemon_env_Dex2OatServer_setSockCreateContext(JNIEnv *env, jclass,
                                                                     jstring contextStr) {
    const char *context = contextStr ? env->GetStringUTFChars(contextStr, nullptr) : nullptr;
    if (contextStr && !context) {
        // Only OutOfMemoryError puts us here, and it is pending: returning into Java with it still
        // set would surface it at the next unrelated call.
        env->ExceptionClear();
        return false;
    }
    int ret = setsockcreatecon_raw(context);
    if (context) env->ReleaseStringUTFChars(contextStr, context);
    return ret == 0;
}

extern "C" JNIEXPORT jstring JNICALL
Java_org_matrix_vector_daemon_env_Dex2OatServer_getSockPath(JNIEnv *env, jobject) {
    return env->NewStringUTF("5291374ceda0aef7c5d86cd2a4f6a3ac\0");
}
