package dev.realitypending.fabric1211.sodium0613;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.gl.Framebuffer;
import org.lwjgl.opengl.*;
import dev.realitypending.core.*;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.IdentityHashMap;
import java.nio.file.Files;
import java.nio.file.Path;

/** A headless regression using the installed Minecraft cache and framebuffer filter implementation. */
public final class BlurStateChecks {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) throw new IllegalArgumentException("Pass the EGL bridge path");
        System.load(args[0]); HeadlessGlContext.create();
        try {
            GL.createCapabilities(); RenderSystem.initRenderThread();
            System.out.println("Renderer: " + GL11.glGetString(GL11.GL_RENDERER));
            boolean expectBroken = args.length > 1 && args[1].equals("expect-broken");
            int atlas = texture(), light = texture(), screen = texture();
            FilterTarget target = new FilterTarget(screen);
            boolean baseline = cycle(false, atlas, light, target, 1, 0, null);
            require(baseline, "Sodium binding sequence without Reality Pending must preserve the atlas");
            System.out.println("PASS: Sodium-only binding control through real Framebuffer.setTexFilter");
            boolean withMod = cycle(true, atlas, light, target, 1, 0, null);
            if (expectBroken) {
                require(!withMod, "Pre-fix Reality Pending must reproduce the cache/atlas binding defect");
                System.out.println("REPRODUCED: old pass restoration desynchronizes the cache and loses atlas binding after blur filtering");
            } else {
                require(withMod, "Reality Pending must leave cache/driver aligned and preserve atlas binding");
                System.out.println("PASS: mod pass restoration keeps real cached and driver state aligned");
                matrix(atlas, light, target, Path.of(args[2]));
            }
            require(GL11.glGetError() == GL11.GL_NO_ERROR, "No GL errors in regression");
        } finally { GL.setCapabilities(null); HeadlessGlContext.destroy(); }
    }

    private static boolean cycle(boolean mod, int atlas, int light, FilterTarget target, int blur, int entryUnit, Runnable activeUploads) {
        // Reset between control and experiment. Direct GL is confined to test setup/read-only probes.
        GL13.glActiveTexture(GlStateManager._getActiveTexture());
        GlStateManager._activeTexture(GL13.GL_TEXTURE0); GlStateManager._bindTexture(0);
        GlStateManager._bindTexture(atlas);
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + entryUnit);
        AdapterGate.extended = mod;
        var saved = mod ? SodiumRuntime.beginPass() : null;
        // Exactly the cached calls made by DefaultShaderInterface.bindTexture (verified in pinned JAR).
        GlStateManager._activeTexture(GL13.GL_TEXTURE0); GlStateManager._bindTexture(atlas);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1); GlStateManager._bindTexture(light);
        if (activeUploads != null) activeUploads.run();
        if (mod) SodiumRuntime.endPass(saved);
        boolean synchronizedState = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) == GlStateManager._getActiveTexture();
        if (blur >= 1) {
            target.texFilter = GL11.GL_NEAREST;
            target.setTexFilter(GL11.GL_LINEAR); // PostEffectProcessor's pre-pass filter transition.
            target.setTexFilter(GL11.GL_NEAREST); // PostEffectProcessor's final filter restoration.
        }
        GlStateManager._activeTexture(GL13.GL_TEXTURE0); GlStateManager._bindTexture(atlas);
        boolean atlasBound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D) == atlas;
        if (activeUploads == null && entryUnit == 0 && blur == 1) {
            System.out.printf("%s: cache/driver agree=%s; atlas rebound=%s%n", mod ? "Reality Pending" : "Sodium-only", synchronizedState, atlasBound);
        }
        return synchronizedState && atlasBound;
    }

    private static void matrix(int atlas, int light, FilterTarget target, Path shaderFixtures) throws Exception {
        // Exercise the real metadata allocation and per-region progress upload, not a copied implementation.
        var catalogBuilder = new TextureCatalog.Builder(1);
        int source = catalogBuilder.addSource(new TextureCatalog.Sprite("source", new SpriteRectangle(0,0,.5f,1), AlphaProfile.FULLY_OPAQUE, true, false));
        int candidate = catalogBuilder.addSource(new TextureCatalog.Sprite("candidate", new SpriteRectangle(.5f,0,1,1), AlphaProfile.FULLY_OPAQUE, true, false));
        catalogBuilder.addCandidate(candidate, TexturePool.OPAQUE);
        var constructor = LiveCatalog.class.getDeclaredConstructor(TextureCatalog.class, IdentityHashMap.class);
        constructor.setAccessible(true);
        SodiumRuntime.catalog = constructor.newInstance(catalogBuilder.build(), new IdentityHashMap<>());
        Method metadataUpload = SodiumRuntime.class.getDeclaredMethod("ensureCatalogGpu"); metadataUpload.setAccessible(true);
        Class<?> regionType = Class.forName(SodiumRuntime.class.getName() + "$SearchRegion");
        var regionConstructor = regionType.getDeclaredConstructor(); regionConstructor.setAccessible(true);
        Object region = regionConstructor.newInstance();
        Field sections = regionType.getDeclaredField("sections"); sections.setAccessible(true);
        Field pending = regionType.getDeclaredField("pendingSections"); pending.setAccessible(true);
        Method upload = regionType.getDeclaredMethod("upload"); upload.setAccessible(true);
        Method delete = regionType.getDeclaredMethod("delete"); delete.setAccessible(true);
        SectionSearch search = new SectionSearch(0,0,0);
        search.adopt(SearchLayout.fixture(new short[]{0}, new float[]{12}, new float[]{-1}), 0);
        ((SectionSearch[]) sections.get(region))[0] = search; pending.setInt(region, 1);
        Runnable active = () -> {
            int entered = GlStateManager._getActiveTexture();
            try { metadataUpload.invoke(null); search.dirty = true; upload.invoke(region); }
            catch (ReflectiveOperationException error) { throw new AssertionError(error); }
            require(entered == GlStateManager._getActiveTexture(), "Upload helpers restore the unit they entered with");
            require(entered == GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE), "Uploads keep driver/cache aligned");
        };
        // Prior foreign bindings must survive as well, including a ranged UBO and a separate generic binding.
        int alignment = GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_OFFSET_ALIGNMENT);
        int previousUbo = GL15.glGenBuffers(), genericUbo = GL15.glGenBuffers();
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, previousUbo);
        GL15.glBufferData(GL31.GL_UNIFORM_BUFFER, alignment + 4096L, GL15.GL_STATIC_DRAW);
        GL30.glBindBufferRange(GL31.GL_UNIFORM_BUFFER, 7, previousUbo, alignment, 4096);
        GL15.glBindBuffer(GL31.GL_UNIFORM_BUFFER, genericUbo);
        int[] previousTextures = new int[3], previousSamplers = new int[3];
        for (int i = 0; i < 3; i++) {
            GlStateManager._activeTexture(GL13.GL_TEXTURE0 + 8 + i);
            previousTextures[i] = GL11.glGenTextures(); GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, previousTextures[i]);
            previousSamplers[i] = GL33.glGenSamplers(); GL33.glBindSampler(8 + i, previousSamplers[i]);
        }
        int[] programs = {program(shaderFixtures, "solid"), program(shaderFixtures, "cutout"), program(shaderFixtures, "solid")};
        int framebuffer = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        for (int blur : new int[]{0,1,7}) for (boolean searching : new boolean[]{true,false}) {
            for (int repeat = 0; repeat < 20; repeat++) for (int pass = 0; pass < 3; pass++) {
                GL20.glUseProgram(programs[pass]);
                GlStateManager._enableDepthTest();
                GlStateManager._depthMask(pass != 2);
                if (pass == 2) GlStateManager._enableBlend(); else GlStateManager._disableBlend();
                int entry = repeat % 3 == 2 ? 5 : repeat % 3;
                require(cycle(true, atlas, light, target, blur, entry, searching ? active : () -> {}),
                        "Repeated blur transition " + blur + "/" + searching + "/" + pass);
                require(GL30.glGetIntegeri(GL31.GL_UNIFORM_BUFFER_BINDING,7) == previousUbo, "Indexed UBO restored");
                require(GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_START,7) == alignment, "UBO range offset restored");
                require(GL32.glGetInteger64i(GL31.GL_UNIFORM_BUFFER_SIZE,7) == 4096, "UBO range size restored");
                require(GL11.glGetInteger(GL31.GL_UNIFORM_BUFFER_BINDING) == genericUbo, "Generic UBO restored");
                require(GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM) == programs[pass], "Terrain program preserved");
                require(GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) == framebuffer, "Draw framebuffer preserved");
                require(GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING) == framebuffer, "Read framebuffer preserved");
                require(GL11.glIsEnabled(GL11.GL_DEPTH_TEST), "Depth test preserved");
                require(GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK) == (pass != 2), "Depth write state preserved");
                require(GL11.glIsEnabled(GL11.GL_BLEND) == (pass == 2), "Blend state preserved");
                int entered = GlStateManager._getActiveTexture();
                for (int i=0;i<3;i++) {
                    GlStateManager._activeTexture(GL13.GL_TEXTURE0+8+i);
                    require(GL11.glGetInteger(GL31.GL_TEXTURE_BINDING_BUFFER) == previousTextures[i], "Foreign texture buffer restored");
                    require(GL30.glGetIntegeri(GL33.GL_SAMPLER_BINDING,8+i) == previousSamplers[i], "Sampler binding preserved");
                }
                GlStateManager._activeTexture(entered);
            }
            System.out.printf("PASS: blur=%d, %s, 20 open/close state cycles across three terrain pass boundaries%n", blur, searching ? "active uploads" : "resolved");
        }
        delete.invoke(region);
        GL20.glUseProgram(0);
        for (int program : programs) GL20.glDeleteProgram(program);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER,0); GL30.glDeleteFramebuffers(framebuffer);
        System.out.println("State matrix tests real framebuffer filtering and upload helpers; it does not drive the pause-menu UI.");
    }

    private static int program(Path fixtures, String variant) throws Exception {
        int vertex = shader(GL20.GL_VERTEX_SHADER, Files.readString(fixtures.resolve(variant + ".vert")));
        int fragment = shader(GL20.GL_FRAGMENT_SHADER, Files.readString(fixtures.resolve(variant + ".frag")));
        int program = GL20.glCreateProgram();
        GL20.glAttachShader(program, vertex); GL20.glAttachShader(program, fragment);
        GL20.glBindAttribLocation(program,0,"a_Position"); GL20.glBindAttribLocation(program,1,"a_Color");
        GL20.glBindAttribLocation(program,2,"a_TexCoord"); GL20.glBindAttribLocation(program,3,"a_LightAndData");
        GL20.glLinkProgram(program);
        require(GL20.glGetProgrami(program,GL20.GL_LINK_STATUS) != 0, GL20.glGetProgramInfoLog(program));
        GL20.glDeleteShader(vertex); GL20.glDeleteShader(fragment);
        return program;
    }
    private static int shader(int type, String source) {
        int shader = GL20.glCreateShader(type);
        GL20.glShaderSource(shader,source); GL20.glCompileShader(shader);
        require(GL20.glGetShaderi(shader,GL20.GL_COMPILE_STATUS) != 0,GL20.glGetShaderInfoLog(shader));
        return shader;
    }

    private static int texture() {
        int texture = GL11.glGenTextures();
        GlStateManager._bindTexture(texture);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 1, 1, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE,
                new int[]{-1});
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        return texture;
    }
    private static final class FilterTarget extends Framebuffer {
        FilterTarget(int texture) { super(false); colorAttachment = texture; texFilter = GL11.GL_NEAREST; }
    }
    private static void require(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
