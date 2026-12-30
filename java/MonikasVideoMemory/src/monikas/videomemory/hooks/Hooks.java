package monikas.videomemory.hooks;

import java.nio.IntBuffer;
import me.zed_0xff.zombie_buddy.Patch;
import monikas.videomemory.Creators;
import monikas.videomemory.DepthTiles;
import zombie.core.textures.TextureID;
import zombie.tileDepth.TileDepthTexture;

public final class Hooks {
    private Hooks() {
    }

    @Patch(className = "org.lwjgl.opengl.GL11C", methodName = "glGenTextures", strictMatch = true)
    public static class GenTexture {
        @Patch.OnExit
        public static void exit(@Patch.Return int name) {
            Creators.created(0, name);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL11C", methodName = "glGenTextures")
    public static class GenTexturesBuffer {
        @Patch.OnExit
        public static void exit(IntBuffer names) {
            Creators.created(0, names);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL11C", methodName = "glGenTextures")
    public static class GenTexturesArray {
        @Patch.OnExit
        public static void exit(int[] names) {
            Creators.created(0, names);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL45C", methodName = "glCreateTextures")
    public static class CreateTexture {
        @Patch.OnExit
        public static void exit(int target, @Patch.Return int name) {
            Creators.created(0, name);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL45C", methodName = "glCreateTextures")
    public static class CreateTexturesBuffer {
        @Patch.OnExit
        public static void exit(int target, IntBuffer names) {
            Creators.created(0, names);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL45C", methodName = "glCreateTextures")
    public static class CreateTexturesArray {
        @Patch.OnExit
        public static void exit(int target, int[] names) {
            Creators.created(0, names);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL43", methodName = "glTextureView")
    public static class TextureView {
        @Patch.OnExit
        public static void exit(@Patch.Argument(0) int name) {
            Creators.viewed(name);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL15C", methodName = "glGenBuffers", strictMatch = true)
    public static class GenBuffer {
        @Patch.OnExit
        public static void exit(@Patch.Return int name) {
            Creators.created(1, name);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL15C", methodName = "glGenBuffers")
    public static class GenBuffersBuffer {
        @Patch.OnExit
        public static void exit(IntBuffer names) {
            Creators.created(1, names);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL15C", methodName = "glGenBuffers")
    public static class GenBuffersArray {
        @Patch.OnExit
        public static void exit(int[] names) {
            Creators.created(1, names);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL45C", methodName = "glCreateBuffers", strictMatch = true)
    public static class CreateBuffer {
        @Patch.OnExit
        public static void exit(@Patch.Return int name) {
            Creators.created(1, name);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL45C", methodName = "glCreateBuffers")
    public static class CreateBuffersBuffer {
        @Patch.OnExit
        public static void exit(IntBuffer names) {
            Creators.created(1, names);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL45C", methodName = "glCreateBuffers")
    public static class CreateBuffersArray {
        @Patch.OnExit
        public static void exit(int[] names) {
            Creators.created(1, names);
        }
    }

    @Patch(className = "org.lwjgl.opengl.GL30C", methodName = "glGenRenderbuffers", strictMatch = true)
    public static class GenRenderbuffer {
        @Patch.OnExit
        public static void exit(@Patch.Return int name) {
            Creators.created(2, name);
        }
    }

    @Patch(className = "zombie.core.textures.TextureID", methodName = "generateHwId")
    public static class GameTexture {
        @Patch.OnEnter
        public static void enter(@Patch.This TextureID texture) {
            Creators.textureStarted(texture);
        }

        @Patch.OnExit
        public static void exit(@Patch.This TextureID texture) {
            Creators.textureMade(texture);
        }
    }

    @Patch(className = "zombie.tileDepth.TileDepthTexture", methodName = "updateGPUTexture")
    public static class DepthTile {
        @Patch.OnEnter
        public static void enter(@Patch.This TileDepthTexture tile) {
            DepthTiles.prepare(tile);
        }
    }
}
