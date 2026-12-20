import json, os, pathlib
root=pathlib.Path.cwd()
v=json.load(open(root/'versions/钢铁战役/钢铁战役.json'))
libdir=root/'libraries'
cp=[]
for l in v.get('libraries',[]):
    art=l.get('downloads',{}).get('artifact',{})
    p=art.get('path')
    if p:
        f=libdir/p
        if f.exists(): cp.append(str(f))
# forge client/universal + srg client
cp.append(str(libdir/'net/minecraftforge/forge/1.20.1-47.4.29/forge-1.20.1-47.4.29-universal.jar'))
# dedupe
seen=set(); out=[]
for p in cp:
    if p not in seen: seen.add(p); out.append(p)
cpstr=os.pathsep.join(out)
modpath=os.pathsep.join(str(libdir/x) for x in [
 'cpw/mods/bootstraplauncher/1.1.2/bootstraplauncher-1.1.2.jar',
 'cpw/mods/securejarhandler/2.1.10/securejarhandler-2.1.10.jar',
 'org/ow2/asm/asm-commons/9.9.1/asm-commons-9.9.1.jar',
 'org/ow2/asm/asm-util/9.9.1/asm-util-9.9.1.jar',
 'org/ow2/asm/asm-analysis/9.9.1/asm-analysis-9.9.1.jar',
 'org/ow2/asm/asm-tree/9.9.1/asm-tree-9.9.1.jar',
 'org/ow2/asm/asm/9.9.1/asm-9.9.1.jar',
 'net/minecraftforge/JarJarFileSystems/0.3.19/JarJarFileSystems-0.3.19.jar'])
args=['-XstartOnFirstThread',
 f'-Djava.library.path={root}/versions/钢铁战役/natives-macos-arm64',
 f'-Djna.tmpdir={root}/versions/钢铁战役/natives-macos-arm64',
 f'-Dorg.lwjgl.system.SharedLibraryExtractPath={root}/versions/钢铁战役/natives-macos-arm64',
 f'-Dio.netty.native.workdir={root}/versions/钢铁战役/natives-macos-arm64',
 '-Dminecraft.launcher.brand=steel','-Dminecraft.launcher.version=1',
 '-Djava.net.preferIPv6Addresses=system',
 f'-DignoreList=bootstraplauncher,securejarhandler,asm-commons,asm-util,asm-analysis,asm-tree,asm,JarJarFileSystems,client-extra,fmlcore,javafmllanguage,lowcodelanguage,mclanguage,forge-,钢铁战役.jar',
 '-DmergeModules=jna-5.10.0.jar,jna-platform-5.10.0.jar',
 f'-DlibraryDirectory={libdir}',
 '-p',modpath,'--add-modules','ALL-MODULE-PATH',
 '--add-opens','java.base/java.util.jar=cpw.mods.securejarhandler',
 '--add-opens','java.base/java.lang.invoke=cpw.mods.securejarhandler',
 '--add-exports','java.base/sun.security.util=cpw.mods.securejarhandler',
 '--add-exports','jdk.naming.dns/com.sun.jndi.dns=java.naming',
 '-cp',cpstr,
 'cpw.mods.bootstraplauncher.BootstrapLauncher',
 '--username','Dev','--version','钢铁战役',
 '--gameDir',str(root),'--assetsDir',str(root/'assets'),
 '--assetIndex','5','--uuid','00000000000000000000000000000000',
 '--accessToken','0','--clientId','0','--xuid','0','--userType','legacy',
 '--versionType','release',
 '--quickPlaySingleplayer','钢铁战役',
 '--launchTarget','forgeclient',
 '--fml.forgeVersion','47.4.29','--fml.mcVersion','1.20.1',
 '--fml.forgeGroup','net.minecraftforge','--fml.mcpVersion','20230612.114412']
# write sh with proper quoting
import shlex
script='#!/bin/bash\ncd '+shlex.quote(str(root))+'\nexec /Library/Java/JavaVirtualMachines/jdk-17.0.2.jdk/Contents/Home/bin/java \\\n'
script+=' \\\n'.join('  '+shlex.quote(a) for a in args)+'\n'
pathlib.Path('launch.sh').write_text(script)
os.chmod('launch.sh',0o755)
print('classpath',len(out),'entries; script written')
