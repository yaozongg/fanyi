package com.fanyi.app;

/** 手机的小核会拖慢计算，只用一半核心。 */
final class Cpu {
    static final int THREADS = Math.max(2, Math.min(4, Runtime.getRuntime().availableProcessors() / 2));
    private Cpu() {}
}
