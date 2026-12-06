package com.xlxyvergil.xlvergilbaubles;

/**
 * 骨架冒烟测试占位。
 *
 * <p>本工程刻意不引入 JUnit（构建里没有任何 test 依赖，且项目的既有自测范式是
 * {@code gradlew -Pxlvb_selftest=true runServer} 的无头自测），因此这里放一个
 * <b>零依赖</b>的普通 Java 类：{@code gradlew build} 的 compileTestJava 会编译它，
 * 需要时也能直接用 {@code java -cp build/classes/java/test com.xlxyvergil.xlvergilbaubles.SkeletonSmokeTest}
 * 跑一遍，确认骨架的测试源码集是通的。
 *
 * <p>[TODO: Agent C] 把这里的常量断言换成真正的单元测试（或随自测范式一起接到 runServer 自测里）。
 */
public final class SkeletonSmokeTest {

    private SkeletonSmokeTest() {
    }

    public static void main(final String[] args) {
        check(true, "骨架测试源码集可编译可运行");
        check(Xlvergilbaubles.MODID != null && !Xlvergilbaubles.MODID.isEmpty(), "MODID 非空");
        check("xlvergilbaubles".equals(Xlvergilbaubles.MODID), "MODID 为 xlvergilbaubles");
        System.out.println("SkeletonSmokeTest OK (modid=" + Xlvergilbaubles.MODID + ")");
    }

    private static void check(final boolean condition, final String message) {
        if (!condition) {
            throw new AssertionError("SkeletonSmokeTest failed: " + message);
        }
    }
}
