# LimitOff

三星 OneUI 9（Android 17 / SDK 37）的 LSPosed 限制解除模块。基于 **libxposed API 102**，运行在 `system_server`（`android` 进程）内，不修改系统分区文件，不需要给模块授予 root。

## 功能

| 开关（`conf` 偏好键） | 作用 | Hook 目标 |
|---|---|---|
| `remove_aasa_limit` 移除三星 AASA 策略限制 | 绕过 ASKS / SafeInstall 的未知来源安装拦截 | `com.android.server.asks.ASKSManagerService.checkUnknownSourcePackage` 返回 `0`；`isTrustedStore` 返回 `true` |
| `remove_sign_verify` 移除系统分区签名校验 | 允许签名不一致的系统应用 / 重签系统 APK | `SigningDetails.checkCapability`（能力位 4、16 放行）、`hasCommonAncestor`、`InstallPackageHelper.doesSignatureMatchForPermissions` |
| `disable_share_user` 移除共享用户安装校验 | 允许不同签名应用加入同一 `sharedUserId` | `PackageManagerServiceUtils.canJoinSharedUserId` 返回 `true`；`ReconcilePackageUtils.ALLOW_NON_PRELOADS_SYSTEM_SHAREDUIDS` 置 `true` |
| `allow_downgrade` 允许应用降级安装 | 跳过 `INSTALL_FAILED_VERSION_DOWNGRADE` | `PackageManagerServiceUtils.checkDowngrade(long, int, String[], int[], PackageInfoLite)` 返回 `null` |
| `allow_screenshot` 禁用截图安全性检查 | 去掉窗口 `FLAG_SECURE`，允许截图 / 录屏 | `WindowManagerService.addWindow`、`WindowState` 构造器清除 `0x2000` 标志位 |

所有开关默认开启，在模块设置页切换，**修改后需重启手机**。日志标签 `LimitOff`，可在 LSPosed 日志中查看每个 hook 是否安装成功。

## 环境要求

- 设备：三星 OneUI 9（Android 17 / SDK 37），其他 OneUI 版本未适配（PMS 方法签名不同）
- 框架：LSPosed 2.2.x（libxposed API 102），依赖 KernelSU / Magisk + Zygisk
- 作用域：仅勾选 **系统框架**（`android`）

## 安装

1. 安装 `app-release.apk`
2. LSPosed 中启用 LimitOff，作用域勾选「系统框架」
3. 重启手机
4. 在 LSPosed 日志中过滤 `LimitOff`，确认各 hook 输出 `hooked ...` 而非 `not found` / `failed`

## 构建

需要 JDK 17、Android SDK（platform 34、build-tools 34）、Gradle 8.7。工程使用 AGP 8.5.2，仓库指向阿里云 Maven 镜像。

```bash
# 可选：在根目录放 keystore.properties 使用自己的签名
# storeFile=../release.jks
# storePassword=...
# keyAlias=...
# keyPassword=...
# 没有该文件时回退到 ~/.android/debug.keystore

gradle -p . assembleRelease
# 产物：app/build/outputs/apk/release/app-release.apk
```

## 已知限制

- 只管 PMS 层的签名与安装校验。改 `/system` 分区 APK 仍受 AVB / dm-verity 约束，需要 vbmeta 补丁或 Magisk systemless 覆盖
- 全局清除 `FLAG_SECURE` 会让依赖硬件 DRM 的应用（如部分流媒体）黑屏，属于预期取舍
- `remove_sign_verify` 中的 `doesSignatureMatchForPermissions` 只在包名匹配时放行，`hasCommonAncestor` 只在安装 / 扫描调用链上放行，避免影响运行期权限校验
- 仅按 OneUI 9 的 `services.jar` 实机核对过方法签名，未在其他版本测试

## 免责声明

仅供学习研究与个人设备使用。解锁 Bootloader、刷机、使用本模块导致的设备异常、数据丢失、Knox 熔断（0x1）、保修失效等问题由使用者自行承担。
