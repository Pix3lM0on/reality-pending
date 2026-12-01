/* Tiny EGL bridge for Java tests of Minecraft's actual cached GL state. No window is created. */
#include <jni.h>
#include <EGL/egl.h>
#include <EGL/eglext.h>

static EGLDisplay display;
static EGLSurface surface;
static EGLContext context;
JNIEXPORT void JNICALL Java_dev_realitypending_fabric1211_sodium0613_HeadlessGlContext_create(JNIEnv *env, jclass type) {
    (void)type;
    PFNEGLGETPLATFORMDISPLAYEXTPROC get_display = (PFNEGLGETPLATFORMDISPLAYEXTPROC)eglGetProcAddress("eglGetPlatformDisplayEXT");
    if (!get_display) goto fail;
    display = get_display(EGL_PLATFORM_SURFACELESS_MESA, EGL_DEFAULT_DISPLAY, 0);
    EGLint major,minor;
    if (!eglInitialize(display,&major,&minor) || !eglBindAPI(EGL_OPENGL_API)) goto fail;
    EGLint config_attributes[] = {EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_BIT,
        EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
    EGLConfig config; EGLint count;
    if (!eglChooseConfig(display,config_attributes,&config,1,&count) || !count) goto fail;
    EGLint context_attributes[] = {EGL_CONTEXT_MAJOR_VERSION,3,EGL_CONTEXT_MINOR_VERSION,3,
        EGL_CONTEXT_OPENGL_PROFILE_MASK,EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT,EGL_NONE};
    context=eglCreateContext(display,config,EGL_NO_CONTEXT,context_attributes);
    EGLint dimensions[] = {EGL_WIDTH,8,EGL_HEIGHT,8,EGL_NONE};
    surface=eglCreatePbufferSurface(display,config,dimensions);
    if (eglMakeCurrent(display,surface,surface,context)) return;
fail:
    (*env)->ThrowNew(env,(*env)->FindClass(env,"java/lang/IllegalStateException"),"Cannot initialize surfaceless EGL context");
}
JNIEXPORT void JNICALL Java_dev_realitypending_fabric1211_sodium0613_HeadlessGlContext_destroy(JNIEnv *env, jclass type) {
    (void)env; (void)type;
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface); eglDestroyContext(display,context); eglTerminate(display);
}
