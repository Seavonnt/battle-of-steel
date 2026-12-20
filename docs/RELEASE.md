# 完整客户端发行流程（GitHub Releases）

完整客户端约 5.6 GB（含 MC/Forge/Mod/资源包/光影/启动器/自带 JRE），**超过 GitHub Releases 单附件 2 GiB 限制**，因此按 1.8 GiB 分卷上传。

## 打包

1. 准备干净的客户端目录：删除 `tools/`、`logs/`、`crash-reports/`、`saves/*/playerdata|stats|advancements|entities`、`.DS_Store`、`*.orig` 以及任何个人账号/密钥文件（`config/gzl_remember.txt`、`config/steel_username.txt`、`config/steel_profile.json`、`config/launcher.json`、`usernamecache.json`、`usercache.json`、`ops.json`、`servers.dat`、`saves/*/session.lock` 等）。
2. 将 `runtime/`（JRE 17：bin/lib/conf/legal，去掉 jmods/include/man/src.zip）放入客户端目录，启动脚本会优先使用 `runtime/bin/java`。
3. 清理 `options.txt`：`fullscreen:true`，移除 `fullscreenResolution`（由启动器按显示器选择）；保留其余按键/画质设置。
4. 打 zip 并分卷（示例）：

```bash
cd /tmp/steel_client_release
zip -q -r -1 "/path/out/BattlesOfSteel-client-v1.3.23.zip" "钢铁战役" -x '*.DS_Store'
split -b 1800m "/path/out/BattlesOfSteel-client-v1.3.23.zip" "/path/out/BattlesOfSteel-client-v1.3.23.zip.part"
# 生成 SHA256SUMS.txt 与 manifest.json
```

5. 分卷命名建议：`BattlesOfSteel-client-v1.3.23.zip.001`、`.002`…；安装脚本 `cat` 合并后 `unzip`。

## 上传（GitHub Releases）

```bash
# 源码仓库只放源码（本仓库），完整客户端传到 Releases；不要提交大文件到 git 历史
gh release create v1.3.23 \
  --title "钢铁战役 v1.3.23" \
  --notes-file release-notes.md \
  BattlesOfSteel-client-v1.3.23.zip.0* SHA256SUMS.txt manifest.json
```

- 源码仓库公开 = 源码可见（不是开源，默认保留所有权利）；若源码也要保密，用私有仓库 + 私有 Releases（外部无法直接下载），此时完整客户端需放对象存储/自建服务器，或单独开一个“仅发行”公开仓库（只放 README/LICENSE/Release 附件）。
- 公开 Releases 无 GZL 登录限制；如需“登录后下载”，请用对象存储/自建服务器 + 登录鉴权发链接。
- GitHub 下载带宽不占你的服务器限速；但单附件 ≤ 2 GiB，必须分卷。
- 分卷下载后需合并校验：`shasum -a 256 -c SHA256SUMS.txt`。
