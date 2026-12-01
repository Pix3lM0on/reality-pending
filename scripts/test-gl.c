/* Headless rendering check for the actual patched Sodium shaders and encoded vertex fixture.
 * Uses a surfaceless EGL desktop GL context. This is not a Minecraft runtime test or benchmark.
 * Build: cc -std=c11 -O2 scripts/test-gl.c -o build/direct/test-gl -lEGL -lGL
 * Run: build/direct/test-gl build/direct/verified-shaders
 */
#define GL_GLEXT_PROTOTYPES 1
#include <EGL/egl.h>
#include <EGL/eglext.h>
#include <GL/glcorearb.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static void check(int success, const char *message) {
    if (!success) { fprintf(stderr, "FAIL: %s\n", message); exit(1); }
}
static char *read_file(const char *directory, const char *name, size_t *size) {
    char path[4096]; snprintf(path, sizeof(path), "%s/%s", directory, name);
    FILE *file = fopen(path, "rb"); check(file != NULL, path);
    fseek(file, 0, SEEK_END); *size = (size_t) ftell(file); rewind(file);
    char *data = calloc(*size + 1, 1); check(data != NULL, "File allocation");
    check(fread(data, 1, *size, file) == *size, "Read fixture"); fclose(file); return data;
}
static GLuint shader(const char *directory, const char *name, GLenum type) {
    size_t size; char *text = read_file(directory, name, &size);
    GLuint object = glCreateShader(type); const char *source = text;
    glShaderSource(object, 1, &source, NULL); glCompileShader(object); free(text);
    GLint success; glGetShaderiv(object, GL_COMPILE_STATUS, &success);
    if (!success) { char log[8192]; glGetShaderInfoLog(object, sizeof(log), NULL, log); fprintf(stderr, "%s\n", log); }
    check(success, name); return object;
}
static GLuint program(const char *directory, const char *prefix) {
    char path[64]; snprintf(path, sizeof(path), "%s.vert", prefix);
    GLuint vertex = shader(directory, path, GL_VERTEX_SHADER);
    snprintf(path, sizeof(path), "%s.frag", prefix);
    GLuint fragment = shader(directory, path, GL_FRAGMENT_SHADER);
    GLuint object = glCreateProgram(); glAttachShader(object, vertex); glAttachShader(object, fragment);
    glBindAttribLocation(object, 0, "a_Position"); glBindAttribLocation(object, 1, "a_Color");
    glBindAttribLocation(object, 2, "a_TexCoord"); glBindAttribLocation(object, 3, "a_LightAndData");
    glBindFragDataLocation(object, 0, "fragColor"); glLinkProgram(object);
    GLint success; glGetProgramiv(object, GL_LINK_STATUS, &success);
    if (!success) { char log[8192]; glGetProgramInfoLog(object, sizeof(log), NULL, log); fprintf(stderr, "%s\n", log); }
    check(success, "Link real Sodium shader"); glDeleteShader(vertex); glDeleteShader(fragment); return object;
}
static void uniform_i(GLuint object, const char *name, int value) { glUniform1i(glGetUniformLocation(object, name), value); }
static unsigned int mix(unsigned int value) {
    value^=value>>16; value*=0x7feb352du; value^=value>>15; value*=0x846ca68bu; return value^(value>>16);
}
static GLuint progress_buffer;
static float progress_record[4];
static float forced_previous=-2;
static float jitter(unsigned int seed) { return (mix(seed^0x68bc21ebu)>>8)*(1.0f/16777216.0f); }
static unsigned int gcd(unsigned int a, unsigned int b) { while(b) {unsigned int r=a%b;a=b;b=r;}return a; }
static unsigned int candidate(unsigned int seed, unsigned int attempt, unsigned int count) {
    unsigned int step=1+mix(seed)%(count-1);
    while(gcd(step,count)!=1) step=step==count-1?1:step+1;
    return (seed%count+attempt*step)%count;
}
static unsigned int rank(unsigned int seed, unsigned int target, unsigned int count) {
    for(unsigned int i=0;i<count;i++)if(candidate(seed,i,count)==target)return i;
    check(0,"Permutation coverage"); return 0;
}
static void setup(GLuint object) {
    glUseProgram(object);
    float projection[16] = {2,0,0,0, 0,2,0,0, 0,0,1,0, -1,-1,0,1};
    float identity[16] = {1,0,0,0, 0,1,0,0, 0,0,1,0, 0,0,0,1};
    glUniformMatrix4fv(glGetUniformLocation(object,"u_ProjectionMatrix"), 1, GL_FALSE, projection);
    glUniformMatrix4fv(glGetUniformLocation(object,"u_ModelViewMatrix"), 1, GL_FALSE, identity);
    uniform_i(object,"u_BlockTex",0); uniform_i(object,"u_LightTex",2);
    uniform_i(object,"rpSourceRects",8); uniform_i(object,"rpCandidateRects",9);
    uniform_i(object,"rpRegionEnabled",1);
    uniform_i(object,"rpSearchData",10);
    glUniform1f(glGetUniformLocation(object,"rpSearchFraction"),1);
    glUniform2i(glGetUniformLocation(object,"rpPoolCounts"),1,1);
    glUniform2i(glGetUniformLocation(object,"rpPoolOffsets"),0,1);
    glUniform1f(glGetUniformLocation(object,"u_FogStart"),999);
    glUniform1f(glGetUniformLocation(object,"u_FogEnd"),1000);
    glUniformBlockBinding(object,glGetUniformBlockIndex(object,"RPSectionTiming"),7);
}
static void pixels(GLuint object, int pending, float now, int expectedR, int expectedG, int expectedB, int expectedA) {
    uniform_i(object,"rpRegionEnabled",pending);
    progress_record[0]=forced_previous==-2?now:forced_previous;
    progress_record[1]=now;
    glBindBuffer(GL_TEXTURE_BUFFER,progress_buffer);
    glBufferSubData(GL_TEXTURE_BUFFER,0,sizeof(progress_record),progress_record);
    glClearColor(0,0,1,1); glClear(GL_COLOR_BUFFER_BIT);
    glDrawElements(GL_TRIANGLES,6,GL_UNSIGNED_INT,NULL);
    unsigned char rgba[4]; glReadPixels(2,2,1,1,GL_RGBA,GL_UNSIGNED_BYTE,rgba);
    GLenum error = glGetError();
    check(error == GL_NO_ERROR,"No GL errors during real shader draw");
    if (rgba[0]!=expectedR || rgba[1]!=expectedG || rgba[2]!=expectedB || rgba[3]!=expectedA) {
        fprintf(stderr,"Got RGBA %u,%u,%u,%u; expected %d,%d,%d,%d\n",rgba[0],rgba[1],rgba[2],rgba[3],expectedR,expectedG,expectedB,expectedA);
        check(0,"Rendered pixel");
    }
}
int main(int argc, char **argv) {
    check(argc == 2,"Pass the verified shader fixture directory");
    PFNEGLGETPLATFORMDISPLAYEXTPROC get_display = (PFNEGLGETPLATFORMDISPLAYEXTPROC) eglGetProcAddress("eglGetPlatformDisplayEXT");
    check(get_display != NULL,"Surfaceless EGL support");
    EGLDisplay display = get_display(EGL_PLATFORM_SURFACELESS_MESA,EGL_DEFAULT_DISPLAY,NULL);
    EGLint major,minor; check(eglInitialize(display,&major,&minor),"Initialize surfaceless EGL");
    check(eglBindAPI(EGL_OPENGL_API),"Desktop OpenGL API");
    EGLint attributes[] = {EGL_SURFACE_TYPE,EGL_PBUFFER_BIT,EGL_RENDERABLE_TYPE,EGL_OPENGL_BIT,
        EGL_RED_SIZE,8,EGL_GREEN_SIZE,8,EGL_BLUE_SIZE,8,EGL_ALPHA_SIZE,8,EGL_NONE};
    EGLConfig config; EGLint count; check(eglChooseConfig(display,attributes,&config,1,&count) && count>0,"EGL framebuffer config");
    EGLint context_attributes[] = {EGL_CONTEXT_MAJOR_VERSION,3,EGL_CONTEXT_MINOR_VERSION,3,
        EGL_CONTEXT_OPENGL_PROFILE_MASK,EGL_CONTEXT_OPENGL_CORE_PROFILE_BIT,EGL_NONE};
    EGLContext context = eglCreateContext(display,config,EGL_NO_CONTEXT,context_attributes);
    EGLint dimensions[] = {EGL_WIDTH,4,EGL_HEIGHT,4,EGL_NONE};
    EGLSurface surface = eglCreatePbufferSurface(display,config,dimensions);
    check(eglMakeCurrent(display,surface,surface,context),"Make GL context current");
    printf("GL renderer: %s\n",glGetString(GL_RENDERER)); printf("GL version: %s\n",glGetString(GL_VERSION));

    size_t quad_size; char *quad = read_file(argv[1],"quad.bin",&quad_size); check(quad_size==96,"24-byte vertex fixture");
    GLuint vao,vbo,ebo; glGenVertexArrays(1,&vao); glBindVertexArray(vao);
    glGenBuffers(1,&vbo); glBindBuffer(GL_ARRAY_BUFFER,vbo); glBufferData(GL_ARRAY_BUFFER,96,quad,GL_DYNAMIC_DRAW);
    GLuint indices[] = {0,1,2,2,3,0}; glGenBuffers(1,&ebo); glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,ebo);
    glBufferData(GL_ELEMENT_ARRAY_BUFFER,sizeof(indices),indices,GL_STATIC_DRAW);
    glVertexAttribIPointer(0,2,GL_UNSIGNED_INT,24,(void *)0);
    glVertexAttribPointer(1,4,GL_UNSIGNED_BYTE,GL_TRUE,24,(void *)8);
    glVertexAttribIPointer(2,2,GL_UNSIGNED_SHORT,24,(void *)12);
    glVertexAttribIPointer(3,4,GL_UNSIGNED_BYTE,24,(void *)16);
    glVertexAttribIPointer(4,1,GL_UNSIGNED_INT,24,(void *)20);
    for (int i=0;i<5;i++) glEnableVertexAttribArray(i);

    GLuint atlas,light; glGenTextures(1,&atlas); glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,atlas);
    unsigned char colors[] = {255,0,0,255, 0,255,0,255};
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,2,1,0,GL_RGBA,GL_UNSIGNED_BYTE,colors);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST); glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
    glGenTextures(1,&light); glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D,light);
    unsigned char white[] = {255,255,255,255}; glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,1,1,0,GL_RGBA,GL_UNSIGNED_BYTE,white);
    glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST); glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
    float source_rects[] = {0,0,0,0, 0,0,.5f,1}; float candidate_rects[] = {.5f,0,1,1, .5f,0,1,1};
    GLuint rect_buffers[2],rect_textures[2]; glGenBuffers(2,rect_buffers); glGenTextures(2,rect_textures);
    for (int i=0;i<2;i++) {
        glBindBuffer(GL_TEXTURE_BUFFER,rect_buffers[i]);
        glBufferData(GL_TEXTURE_BUFFER,32,i?candidate_rects:source_rects,GL_STATIC_DRAW);
        glActiveTexture(GL_TEXTURE0+8+i); glBindTexture(GL_TEXTURE_BUFFER,rect_textures[i]);
        glTexBuffer(GL_TEXTURE_BUFFER,GL_RGBA32F,rect_buffers[i]);
    }
    float sections[1024] = {0}; for(int i=0;i<256;i++) sections[i*4+3]=-1;
    for(int i=0;i<256;i++) sections[i*4]=-1;
    sections[0]=0; // Sparse record base, not a player anchor or start time.
    GLuint progress_texture; glGenBuffers(1,&progress_buffer); glGenTextures(1,&progress_texture);
    progress_record[2]=0;
    progress_record[3]=1|(1<<7);
    glBindBuffer(GL_TEXTURE_BUFFER,progress_buffer); glBufferData(GL_TEXTURE_BUFFER,sizeof(progress_record),progress_record,GL_DYNAMIC_DRAW);
    glActiveTexture(GL_TEXTURE10); glBindTexture(GL_TEXTURE_BUFFER,progress_texture);
    glTexBuffer(GL_TEXTURE_BUFFER,GL_RGBA32F,progress_buffer);
    GLuint timing; glGenBuffers(1,&timing); glBindBuffer(GL_UNIFORM_BUFFER,timing);
    glBufferData(GL_UNIFORM_BUFFER,sizeof(sections),sections,GL_STATIC_DRAW); glBindBufferBase(GL_UNIFORM_BUFFER,7,timing);
    glViewport(0,0,4,4);
    GLuint solid=program(argv[1],"solid"); setup(solid);
    pixels(solid,1,0,0,255,0,255); pixels(solid,0,0,255,0,0,255); pixels(solid,1,2,255,0,0,255);
    printf("PASS: opaque replacement, inactive and resolved baseline pixels\n");
    forced_previous=0;
    glUniform1f(glGetUniformLocation(solid,"rpSearchFraction"),.5f); pixels(solid,1,1,0,255,0,255);
    glUniform1f(glGetUniformLocation(solid,"rpSearchFraction"),.7f); pixels(solid,1,1,255,0,0,255);
    forced_previous=1;
    glUniform1f(glGetUniformLocation(solid,"rpSearchFraction"),0); pixels(solid,1,2,255,0,0,255);
    forced_previous=-2;
    glUniform1f(glGetUniformLocation(solid,"rpSearchFraction"),1);
    /* A different owner can still be searching at the exact same accumulated progress. */
    unsigned int different=0;
    for(unsigned int x=1;x<16;x++) {
        unsigned int s=mix(x^0x9e3779b9u);
        if(s%2==0 && 1-jitter(s)>.7f) {different=x;break;}
    }
    check(different!=0,"Independent owner fixture");
    progress_record[2]=(float)different; pixels(solid,1,.7f,0,255,0,255);
    progress_record[2]=0; pixels(solid,1,.7f,255,0,0,255);
    printf("PASS: independent block offsets and monotonic inter-tick rendering without synchronized pulses\n");
    for(int i=0;i<4;i++) { GLuint metadata; memcpy(&metadata,quad+i*24+20,4); metadata|=1u<<28; memcpy(quad+i*24+20,&metadata,4); }
    glBindBuffer(GL_ARRAY_BUFFER,vbo); glBufferSubData(GL_ARRAY_BUFFER,0,96,quad);
    colors[3]=64; colors[7]=0; glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,atlas);
    glTexSubImage2D(GL_TEXTURE_2D,0,0,0,2,1,GL_RGBA,GL_UNSIGNED_BYTE,colors);
    pixels(solid,1,0,0,255,0,64); pixels(solid,1,.7f,0,255,0,64); pixels(solid,1,2,255,0,0,64);
    printf("PASS: transparent RGB replacement keeps original alpha, including zero-alpha candidate\n");
    GLuint cutout=program(argv[1],"cutout"); setup(cutout); pixels(cutout,1,0,0,255,0,64);
    colors[3]=0; glTexSubImage2D(GL_TEXTURE_2D,0,0,0,2,1,GL_RGBA,GL_UNSIGNED_BYTE,colors);
    pixels(cutout,1,0,0,0,255,255); printf("PASS: cutout retains the source alpha mask and discard\n");
    /* Three wrong candidates plus the contextual original: exercise a finite, non-wrapping search. */
    for(int i=0;i<4;i++) { GLuint metadata; memcpy(&metadata,quad+i*24+20,4); metadata&=~(1u<<28); memcpy(quad+i*24+20,&metadata,4); }
    glBindBuffer(GL_ARRAY_BUFFER,vbo); glBufferSubData(GL_ARRAY_BUFFER,0,96,quad);
    unsigned char palette[]={255,0,0,255, 255,0,0,255, 255,0,0,255, 255,0,0,255,
        0,255,0,255, 0,0,255,255, 255,255,0,255, 255,255,255,255};
    glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,atlas);
    glTexImage2D(GL_TEXTURE_2D,0,GL_RGBA8,8,1,0,GL_RGBA,GL_UNSIGNED_BYTE,palette);
    float pairs[]={.5f,0,.625f,1, .625f,0,.75f,1, .75f,0,.875f,1,
                   .5f,0,.625f,1, .625f,0,.75f,1, .75f,0,.875f,1};
    glBindBuffer(GL_TEXTURE_BUFFER,rect_buffers[1]); glBufferData(GL_TEXTURE_BUFFER,sizeof(pairs),pairs,GL_STATIC_DRAW);
    setup(solid); glUniform2i(glGetUniformLocation(solid,"rpPoolCounts"),3,3);
    glUniform2i(glGetUniformLocation(solid,"rpPoolOffsets"),0,3);
    unsigned int seed=mix(0x9e3779b9u), correct=rank(seed,3,4), visited=0;
    progress_record[3]=(float)(correct|(rank(mix(0x85ebca6bu),3,4)<<7));
    for(unsigned int attempt=0;attempt<correct;attempt++) {
        unsigned int index=candidate(seed,attempt,4); check((visited&(1u<<index))==0,"Never repeat a candidate");visited|=1u<<index;
        pixels(solid,1,attempt==0?0:(float)attempt-jitter(seed)+.001f,index==2?255:0,index!=1?255:0,index==1?255:0,255);
    }
    pixels(solid,1,(float)correct-jitter(seed),255,0,0,255);
    pixels(solid,1,1000,255,0,0,255); pixels(solid,1,-1,255,0,0,255);
    printf("PASS: seeded search visits no candidate twice and stays original after discovery/exhaustion\n");
    free(quad); glDeleteProgram(solid); glDeleteProgram(cutout);
    eglMakeCurrent(display,EGL_NO_SURFACE,EGL_NO_SURFACE,EGL_NO_CONTEXT);
    eglDestroySurface(display,surface); eglDestroyContext(display,context); eglTerminate(display);
    return 0;
}
