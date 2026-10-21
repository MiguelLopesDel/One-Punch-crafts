package com.onepunchcrafts.client;

import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Field;

/**
 * Works around an LWJGL 3.3.1 bug on Java 21 and later (Minecraft 1.20.1 ships LWJGL 3.3.1; 3.3.3 fixed it).
 *
 * LWJGL keeps per-thread data by copying the JVM's JNI function table and installing the copy on each thread that
 * makes a GL context current (ThreadLocalUtil.setupEnvData). It sizes the copy from the JNI version, but 3.3.1 only
 * knows JNI versions up to 10: on Java 21 it copies 234 entries ("[LWJGL] [ThreadLocalUtil] Unsupported JNI version
 * detected"). Java 21 added IsVirtualThread at entry 234, so on those threads that entry is missing.
 *
 * Nothing calls it, except the debugger agent: with JDWP loaded (the development clients open a port for hotswap),
 * every thread end makes libjdwp call IsVirtualThread (cbThreadEnd, event_callback, isVThread) and jump to address 0.
 * The JVM died as soon as such a thread ended (SIGSEGV at pc=0 in libjdwp.so+0x174a9, seen 2026-10-20 on JBR
 * 21.0.11b1163.116). A minimal LWJGL 3.3.1 program reproduces it on Java 21 with JDWP, and not without JDWP or on 17.
 *
 * The fix, early in mod loading:
 * - set LWJGL's entry count to Java 21's (4 reserved + 232 functions), so later copies are whole;
 * - give the render thread, whose copy was made before the mod loaded, a whole copy.
 * Forge's early loading screen thread copies the table before any mod loads and cannot be reached from here: the
 * development build turns that screen off when it runs on Java 21 (build.gradle, -PdevJava).
 */
public final class LwjglJniTableFix {
    private LwjglJniTableFix() {}

    /** What LWJGL 3.3.1 copies on Java 21: 4 reserved entries and 230 functions. */
    private static final int LWJGL_331_COUNT = 4 + 230;
    /** What the table holds on Java 21: 4 reserved entries and 232 functions, as LWJGL 3.3.3 counts them. */
    private static final int JNI_21_COUNT = 4 + 232;

    /** Whether this LWJGL, on this Java, copies a short table. */
    public static boolean needed() {
        if (Runtime.version().feature() < 21) return false;
        try {
            Class<?> version = Class.forName("org.lwjgl.Version");
            // Read at run time: the constants of the LWJGL compiled against would be inlined.
            int minor = version.getField("VERSION_MINOR").getInt(null), revision = version.getField("VERSION_REVISION").getInt(null);
            int major = version.getField("VERSION_MAJOR").getInt(null);
            return major < 3 || major == 3 && (minor < 3 || minor == 3 && revision < 3);
        } catch (ReflectiveOperationException | LinkageError absent) {
            return false;
        }
    }

    /** Makes the copies LWJGL creates from now on whole. Any thread. */
    public static boolean fixCount() {
        try {
            Class<?> util = Class.forName("org.lwjgl.system.ThreadLocalUtil");
            var unsafe = unsafe();
            Field count = util.getDeclaredField("JNI_NATIVE_INTERFACE_FUNCTION_COUNT");
            Object base = unsafe.staticFieldBase(count);
            long offset = unsafe.staticFieldOffset(count);
            if (unsafe.getInt(base, offset) != LWJGL_331_COUNT) return false;
            unsafe.putInt(base, offset, JNI_21_COUNT);
            return true;
        } catch (ReflectiveOperationException | LinkageError | RuntimeException failed) {
            return false;
        }
    }

    /** Gives the calling thread a whole copy if LWJGL already gave it a short one. */
    public static boolean repairCurrentThread() {
        try {
            Class<?> util = Class.forName("org.lwjgl.system.ThreadLocalUtil");
            var unsafe = unsafe();
            long global = staticLong(util, "JNI_NATIVE_INTERFACE");
            // ThreadLocalUtil.getThreadJNIEnv is private: reach it with the JDK's trusted lookup.
            Field implLookup = MethodHandles.Lookup.class.getDeclaredField("IMPL_LOOKUP");
            var lookup = (MethodHandles.Lookup) unsafe.getObject(unsafe.staticFieldBase(implLookup), unsafe.staticFieldOffset(implLookup));
            long env = (long) lookup.findStatic(util, "getThreadJNIEnv", MethodType.methodType(long.class)).invoke();
            long table = unsafe.getAddress(env);
            if (table == 0 || table == global) return false;
            // The short copy keeps LWJGL's reserved entries (its per-thread data): copy them, then the missing tail.
            long whole = unsafe.allocateMemory((long) JNI_21_COUNT * Long.BYTES);
            unsafe.copyMemory(table, whole, (long) LWJGL_331_COUNT * Long.BYTES);
            for (int entry = LWJGL_331_COUNT; entry < JNI_21_COUNT; entry++)
                unsafe.putAddress(whole + (long) entry * Long.BYTES, unsafe.getAddress(global + (long) entry * Long.BYTES));
            // The short copy stays allocated: LWJGL frees it when the thread ends.
            unsafe.putAddress(env, whole);
            return true;
        } catch (Throwable failed) {
            return false;
        }
    }

    private static long staticLong(Class<?> owner, String name) throws ReflectiveOperationException {
        var unsafe = unsafe();
        Field field = owner.getDeclaredField(name);
        return unsafe.getLong(unsafe.staticFieldBase(field), unsafe.staticFieldOffset(field));
    }

    @SuppressWarnings("removal")
    private static sun.misc.Unsafe unsafe() throws ReflectiveOperationException {
        Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        return (sun.misc.Unsafe) field.get(null);
    }
}
