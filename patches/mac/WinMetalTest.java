import org.lwjgl.glfw.*;
import org.lwjgl.opengl.*;
import java.nio.*;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL43.*;
import static org.lwjgl.system.MemoryUtil.*;

public class WinMetalTest {
    public static void main(String[] args) {
        if (!glfwInit()) { System.out.println("glfwInit failed"); System.exit(1); }
        glfwDefaultWindowHints();
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 4);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 6);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
        long w = glfwCreateWindow(320, 240, "wmgl-test", NULL, NULL);
        if (w == 0) { System.out.println("window creation failed"); System.exit(2); }
        glfwMakeContextCurrent(w);
        GL.createCapabilities();
        System.out.println("GL_VERSION=" + glGetString(GL_VERSION));
        System.out.println("GL_RENDERER=" + glGetString(GL_RENDERER));
        System.out.println("GL_VENDOR=" + glGetString(GL_VENDOR));
        int cs = glCreateShader(GL_COMPUTE_SHADER);
        glShaderSource(cs, "#version 430 core\nlayout(local_size_x = 1) in;\nlayout(std430, binding = 0) buffer B { uint v; };\nvoid main(){ v = 42u; }\n");
        glCompileShader(cs);
        if (glGetShaderi(cs, GL_COMPILE_STATUS) == 0) { System.out.println("compute compile: " + glGetShaderInfoLog(cs)); System.exit(3); }
        int p = glCreateProgram(); glAttachShader(p, cs); glLinkProgram(p);
        if (glGetProgrami(p, GL_LINK_STATUS) == 0) { System.out.println("compute link: " + glGetProgramInfoLog(p)); System.exit(4); }
        int buf = glGenBuffers(); glBindBuffer(GL_SHADER_STORAGE_BUFFER, buf);
        ByteBuffer bb = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()); bb.putInt(0).flip();
        glBufferData(GL_SHADER_STORAGE_BUFFER, bb, GL_DYNAMIC_READ);
        glBindBufferBase(GL_SHADER_STORAGE_BUFFER, 0, buf);
        glUseProgram(p); glDispatchCompute(1, 1, 1); glMemoryBarrier(GL_SHADER_STORAGE_BARRIER_BIT); glFinish();
        ByteBuffer out = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder());
        glGetBufferSubData(GL_SHADER_STORAGE_BUFFER, 0, out);
        System.out.println("compute result=" + out.getInt(0));
        glfwDestroyWindow(w); glfwTerminate();
        System.out.println("WMTEST_OK");
    }
}
