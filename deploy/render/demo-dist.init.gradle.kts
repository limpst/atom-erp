// Render 데모 이미지 전용 init script: :apps:erp-server 에 demoDist task 를 더한다(저장소 빌드 파일은 바꾸지 않음).
// 결과: apps/erp-server/build/demo/lib/*.jar (시험 runtime classpath 전부) + build/demo/classpath.txt
allprojects {
    if (path == ":apps:erp-server") {
        afterEvaluate {
            val sourceSets = extensions.getByType(org.gradle.api.tasks.SourceSetContainer::class.java)
            val cp = sourceSets.getByName("test").runtimeClasspath
            tasks.register("demoDist") {
                dependsOn("testClasses")
                inputs.files(cp)
                val out = layout.buildDirectory.dir("demo").get().asFile
                doLast {
                    val lib = File(out, "lib"); lib.deleteRecursively(); lib.mkdirs()
                    val names = mutableListOf<String>()
                    cp.files.forEachIndexed { i, f ->
                        if (!f.exists()) return@forEachIndexed
                        // 디렉터리(classes · resources)는 jar 로 묶지 않고 그대로 복사, 순서 유지를 위해 번호를 붙인다
                        val name = "%03d-%s".format(i, if (f.isDirectory) f.parentFile.name + "-" + f.name else f.name)
                        if (f.isDirectory) f.copyRecursively(File(lib, name), overwrite = true)
                        else f.copyTo(File(lib, name), overwrite = true)
                        names += "lib/$name"
                    }
                    File(out, "classpath.txt").writeText(names.joinToString(":"))
                }
            }
        }
    }
}
