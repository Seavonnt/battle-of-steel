# 钢铁战役 Windows 启动脚本（PowerShell；由 启动钢铁战役.bat 调用）
$ErrorActionPreference = 'Stop'
$GameDir = $PSScriptRoot
Set-Location -LiteralPath $GameDir

$Java = Join-Path $GameDir 'runtime\bin\java.exe'
if (-not (Test-Path -LiteralPath $Java)) {
    if ($env:STEEL_JAVA -and (Test-Path -LiteralPath $env:STEEL_JAVA)) {
        $Java = $env:STEEL_JAVA
    } else {
        $cmd = Get-Command java.exe -ErrorAction SilentlyContinue
        if ($cmd) { $Java = $cmd.Source }
        else {
            Write-Host '找不到 Java：runtime\bin\java.exe 不存在。请恢复 runtime 目录，或安装 JDK 17 并设置环境变量 STEEL_JAVA。'
            Read-Host '按回车退出'
            exit 1
        }
    }
}

# 玩家名：优先 config\steel_username.txt（GZL 登录后自动写入），否则 Player
$SteelUser = 'Player'
$uf = Join-Path $GameDir 'config\steel_username.txt'
if (Test-Path -LiteralPath $uf) {
    $t = (Get-Content -LiteralPath $uf -TotalCount 1 -Encoding UTF8)
    if ($t) { $t = $t.Trim(); if ($t) { $SteelUser = $t } }
}

$cpEntries = Get-Content -LiteralPath (Join-Path $GameDir 'launch-cp.txt') -Encoding UTF8 | Where-Object { $_.Trim() -ne '' } | ForEach-Object { Join-Path $GameDir $_.Trim() }
$mpEntries = Get-Content -LiteralPath (Join-Path $GameDir 'launch-mp.txt') -Encoding UTF8 | Where-Object { $_.Trim() -ne '' } | ForEach-Object { Join-Path $GameDir $_.Trim() }
$cp = ($cpEntries -join ';')
$mp = ($mpEntries -join ';')
$natives = Join-Path $GameDir 'versions\钢铁战役\natives-windows'
$assets = Join-Path $GameDir 'assets'
$libDir = Join-Path $GameDir 'libraries'

$Xms = if ($env:STEEL_XMS) { $env:STEEL_XMS } else { '4G' }
$Xmx = if ($env:STEEL_XMX) { $env:STEEL_XMX } else { '8G' }

$jargs = @(
    "-Xms$Xms", "-Xmx$Xmx",
    "-XX:+AlwaysPreTouch", "-XX:+UseG1GC", "-XX:+ParallelRefProcEnabled",
    "-XX:MaxGCPauseMillis=20", "-XX:+DisableExplicitGC",
    "-XX:+UnlockExperimentalVMOptions", "-XX:G1NewSizePercent=30", "-XX:G1MaxNewSizePercent=40",
    "-XX:G1HeapRegionSize=8M", "-XX:G1ReservePercent=20", "-XX:G1HeapWastePercent=5",
    "-XX:G1MixedGCCountTarget=4", "-XX:InitiatingHeapOccupancyPercent=15",
    "-XX:G1MixedGCLiveThresholdPercent=90", "-XX:G1RSetUpdatingPauseTimePercent=5",
    "-XX:SurvivorRatio=32", "-XX:MaxTenuringThreshold=1",
    "-Dfml.earlyWindowControl=false",
    "-Djava.library.path=$natives",
    "-Djna.tmpdir=$natives",
    "-Dorg.lwjgl.system.SharedLibraryExtractPath=$natives",
    "-Dio.netty.native.workdir=$natives",
    "-Dminecraft.launcher.brand=steel",
    "-Dminecraft.launcher.version=1",
    "-Djava.net.preferIPv6Addresses=system",
    "-DignoreList=bootstraplauncher,securejarhandler,asm-commons,asm-util,asm-analysis,asm-tree,asm,JarJarFileSystems,client-extra,fmlcore,javafmllanguage,lowcodelanguage,mclanguage,forge-,钢铁战役.jar",
    "-DmergeModules=jna-5.10.0.jar,jna-platform-5.10.0.jar",
    "-DlibraryDirectory=$libDir",
    "-p", $mp,
    "--add-modules", "ALL-MODULE-PATH",
    "--add-opens", "java.base/java.util.jar=cpw.mods.securejarhandler",
    "--add-opens", "java.base/java.lang.invoke=cpw.mods.securejarhandler",
    "--add-exports", "java.base/sun.security.util=cpw.mods.securejarhandler",
    "--add-exports", "jdk.naming.dns/com.sun.jndi.dns=java.naming",
    "-cp", $cp,
    "cpw.mods.bootstraplauncher.BootstrapLauncher",
    "--username", $SteelUser,
    "--version", "钢铁战役",
    "--gameDir", $GameDir,
    "--assetsDir", $assets,
    "--assetIndex", "5",
    "--uuid", "00000000000000000000000000000000",
    "--accessToken", "0",
    "--clientId", "0",
    "--xuid", "0",
    "--userType", "legacy",
    "--versionType", "release",
    "--launchTarget", "forgeclient",
    "--fml.forgeVersion", "47.4.29",
    "--fml.mcVersion", "1.20.1",
    "--fml.forgeGroup", "net.minecraftforge",
    "--fml.mcpVersion", "20230612.114412"
)

Write-Host '正在启动 钢铁战役 ...'
& $Java @jargs
if ($LASTEXITCODE -ne 0) {
    Write-Host "游戏异常退出（退出码 $LASTEXITCODE）。可把报错截图发给作者。"
    Read-Host '按回车退出'
}
