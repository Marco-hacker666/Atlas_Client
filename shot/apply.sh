#!/bin/bash
# apply.sh TARGET : puts the driver and the fake clock into a checkout of Atlas (never into the PR)
set -euo pipefail
H=$(cd "$(dirname "$0")" && pwd); T=$1
cp -r "$H/src/atlas" "$T/src/main/java/"
cd "$T/src/main/java/atlas"
for d in ui module/modules font util/ColorUtil.java util/AnimationUtil.java util/TimerUtil.java util/shader util/font; do
  [ -e "$d" ] || continue
  { grep -rlE 'System\.(currentTimeMillis|nanoTime)\(\)' "$d" || true; } | { grep -v ShotDriver || true; } | while read -r f; do
    sed -i 's/System\.currentTimeMillis()/atlas.shot.Clock.millis()/g; s/System\.nanoTime()/atlas.shot.Clock.nanos()/g' "$f"
  done
done
sed -i 's/atlas.shot.Clock.nanos()/5_000_000_000_000L/' ui/impl/clickgui/atlas/Cosmos.java
python3 - <<'P'
import re
u=open('util/Auras.java').read()
x='    public static EntityLivingBase target() {\n'
assert x in u
y='atlas.ui.impl.clickgui.atlas.ShotDriver.fake'
open('util/Auras.java','w').write(u.replace(x,x+'        if ('+y+' != null) return '+y+';\n'))
s=open('Atlas.java').read()
s=s.replace("        updateDisplayTitle();\n    }\n","        updateDisplayTitle();\n        atlas.ui.impl.clickgui.atlas.ShotDriver.install();\n    }\n",1)
assert 'ShotDriver' in s
open('Atlas.java','w').write(s)
g='../../../../build.gradle.kts'
b=open(g).read()
b=b.replace('vmArgs.add("-Xmx2G")','vmArgs.add("-Xmx3G")\n            vmArgs.add("-Dshot.out=" + (System.getenv("SHOT_OUT") ?: "/tmp/shots"))\n            vmArgs.add("-Dshot.parts=" + (System.getenv("SHOT_PARTS") ?: "all"))\n            vmArgs.add("-Dshot.pictures=" + (System.getenv("SHOT_PICTURES") ?: "false"))\n            programArgs("--width", "854", "--height", "480")')
b=b.replace('    runtimeOnly("me.djtheredstoner:DevAuth-forge-legacy:1.2.1")\n','')
b+='''
// The old runClient task no longer passes Gradle 8's checks, so its action is called from a task of our own.
tasks.register("playClient") {
    val run = tasks.getByName("runClient")
    dependsOn(run.dependsOn)
    dependsOn("classes")
    doLast {
        var type: Class<*>? = run.javaClass
        var config: Any? = null
        while (type != null && config == null) {
            type.declaredFields.filter { it.name == "config" }.forEach { it.isAccessible = true; config = it.get(run) }
            type = type.superclass
        }
        val fields = config!!.javaClass.fields.associate { it.name to it.get(config) }
        println("run config " + fields.filterKeys { it != "envVariables" })
        val dir = file(fields["runDir"] as String)
        dir.mkdirs()
        project.javaexec {
            classpath = (run as JavaExec).classpath
            mainClass.set(fields["mainClass"] as String)
            jvmArgs((fields["vmArgs"] as Iterable<*>).map { it.toString() })
            args((fields["programArgs"] as Iterable<*>).map { it.toString() })
            workingDir = dir
            executable = System.getenv("JAVA_HOME_8_X64") + "/bin/java"
        }
    }
}
'''
open(g,'w').write(b)
P
