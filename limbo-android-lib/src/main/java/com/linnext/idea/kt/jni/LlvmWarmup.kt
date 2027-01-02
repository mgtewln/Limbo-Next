package com.linnext.idea.kt.jni

/**
 * LLVM 预热入口：在 VM 启动之前、后台线程里调用一次。
 *
 * 目的只是把 LLJIT 的一次性初始化（target registry / static ctor）和
 * libLLVM.so 的页载入从 VM 启动路径挪到 app 启动阶段；预热用的 JIT 实例
 * 用完即弃，不参与后续 VM 的编译。
 */
object LlvmWarmup {
    /**
     * @return 0 成功；-1 qemu .so 尚未加载；-2 找不到 limbo_llvm_jit_warmup
     */
    external fun warmup(): Int
}
