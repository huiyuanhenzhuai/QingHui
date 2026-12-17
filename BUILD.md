# 轻回 0.3.11 源码

包名 cn.yin.island，版本号 17。应用源码在 src/cn/yin/island，LSPosed 的入口和作用域在 META-INF/xposed。请先看 README.md 中的适配范围与限制。此包只包含项目源码和构建资料，不含签名密钥、预编译 APK 或第三方开发工具。

## 在 Windows 上构建

使用 PowerShell 7、JDK 17、Android SDK Platform 35 和 Build Tools 35.0.0。build.ps1 直接使用 Android 工具链，无需 Gradle。先将 io.github.libxposed:api:102.0.0 的 AAR 作为 ZIP 打开，取出其中的 classes.jar，重命名为 api102.jar。脚本会校验该文件的 SHA-256。原构建还使用了 org.eclipse.jdt:ecj:3.38.0，放在 SDK 根目录并命名为 ecj.jar。未提供 ECJ 时脚本使用 javac，编译产物可能不同。

在项目根目录执行以下示例。请按本机实际位置修改前两行。将 api102.jar 放入指定的 SDK 目录。建议选择只包含英文字母和数字的解压路径。

```powershell
$Sdk = 'C:\Android\Sdk'
$Jdk = 'C:\Java\jdk17'
$Store = Join-Path $HOME 'qinghui-local.p12'
$env:YIN_SIGN = Read-Host '请输入本地签名密码' -MaskInput
try {
    .\build.ps1 -Sdk $Sdk -Jdk $Jdk -Api "$Sdk\api102.jar" -BuildTools '35.0.0' -Store $Store
} finally {
    Remove-Item Env:YIN_SIGN -ErrorAction SilentlyContinue
}
```

输出为 build\YinIsland.apk。指定的签名文件不存在时，脚本会生成别名为 island 的 PKCS12 密钥。请妥善保存自己的密钥和密码。使用新密钥签出的安装包无法直接覆盖此前发布的同包名 APK。构建脚本不会连接手机或安装模块。

## 运行本地测试

test.ps1 使用原项目的离线测试目录布局。测试使用 JDK 21、Robolectric 4.18.1、JUnit 4.13.2、Android 37 和 ECJ 3.38.0。在上面的构建完成后，按 tests/dependencies.sha256 中相对 SDK 目录的路径放置依赖。测试脚本使用的 android-35/android.jar 可以从 platforms/android-35/android.jar 复制。将测试 JDK 放在 ui-test/jdk21.0.13_1，测试依赖放在 ui-test/lib，Android 模拟运行库放在 ui-test/runtime。然后运行 `.\test.ps1 -Sdk $Sdk`。这些测试模拟了通知入口、横竖屏布局、发送事件和多次绑定，无法代替 HyperOS 真机验证。


