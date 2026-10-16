package com.onepunchcrafts.client.render;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL33C;

/**
 * Measures how long the GPU spends on a stretch of draw calls, without stalling: each frame's two
 * timestamps are read back a few frames later, once the GPU reports them ready. Timestamps
 * ({@code glQueryCounter}) rather than a {@code GL_TIME_ELAPSED} query, which cannot nest and would
 * collide with another mod measuring the same frame. Unavailable without timer queries (GL 3.3 or
 * ARB_timer_query): then {@link #begin} and {@link #end} do nothing and nothing is ever reported.
 */
final class GpuTimer {
    private static final int SLOTS = 4;

    private int[] starts, ends;
    private final boolean[] pending = new boolean[SLOTS];
    private int next;
    private boolean supported, checked;

    boolean supported() {
        if (!checked) {
            checked = true;
            var caps = GL.getCapabilities();
            supported = caps.OpenGL33 || caps.GL_ARB_timer_query;
            if (supported) {
                starts = new int[SLOTS];
                ends = new int[SLOTS];
                GL15C.glGenQueries(starts);
                GL15C.glGenQueries(ends);
            }
        }
        return supported;
    }

    /** Starts this frame's measurement, or false when there is no free slot (the GPU is far behind). */
    boolean begin() {
        if (!supported() || pending[next]) return false;
        GL33C.glQueryCounter(starts[next], GL33C.GL_TIMESTAMP);
        return true;
    }

    void end() {
        GL33C.glQueryCounter(ends[next], GL33C.GL_TIMESTAMP);
        pending[next] = true;
        next = (next + 1) % SLOTS;
    }

    /** Every finished measurement since the last call, in milliseconds, to `sink`. */
    void collect(java.util.function.DoubleConsumer sink) {
        if (!supported) return;
        for (int i = 0; i < SLOTS; i++) {
            if (!pending[i] || GL15C.glGetQueryObjecti(ends[i], GL15C.GL_QUERY_RESULT_AVAILABLE) == 0) continue;
            long start = GL33C.glGetQueryObjecti64(starts[i], GL15C.GL_QUERY_RESULT);
            long end = GL33C.glGetQueryObjecti64(ends[i], GL15C.GL_QUERY_RESULT);
            pending[i] = false;
            if (end >= start) sink.accept((end - start) / 1.0e6);
        }
    }
}
