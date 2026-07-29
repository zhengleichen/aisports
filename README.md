# AIsports

`AIsports` 是一个基于 **Android + Kotlin + Jetpack Compose + CameraX + ML Kit Pose Detection** 开发的运动识别示例项目。

目前项目内已经实现了四种可训练玩法：

- **开合跳**：进入训练页后，先站进屏幕提示区域，倒计时 3 秒后开始自动计数。
- **深蹲**：正对镜头完成下蹲和站起，通过稳定帧状态机自动计数。
- **跳绳**：双脚同时离地并稳定落地后计数，动态地面基线会过滤单脚抬起和短暂抖动。
- **体感切水果**：左右手腕轨迹切中 3D 水果得分，避开炸弹，并记录划拉方向和最高连击。

这个项目是一个 **纯 Android 本地项目**，**没有后端服务依赖，也没有额外的环境变量配置**。只要本地 Android 开发环境正常，拿到源码后就可以直接启动。

## 1. 项目技术栈

- **语言**：Kotlin
- **UI**：Jetpack Compose
- **相机**：CameraX
- **人体识别**：Google ML Kit Pose Detection
- **构建工具**：Gradle Wrapper

## 2. 运行前需要准备什么

第一次接手这个项目的人，建议先确认下面几项：

### 2.1 必装软件

1. **Android Studio**
   - 推荐直接安装 **最新版稳定版**。
   - 这个项目使用了较新的 Android Gradle Plugin（AGP `9.2.1`），如果 Android Studio 版本太旧，可能无法正常同步项目。

2. **Android SDK**
   - 项目配置的 `compileSdk` / `targetSdk` 为 **36**。
   - 因此本机至少需要安装：
     - `Android SDK Platform 36`
     - 对应版本的 `Build-Tools`

3. **JDK**
   - 项目编译目标是 **Java 11**。
   - 一般直接使用 Android Studio 自带的 **Embedded JDK** 即可，不需要单独安装。

### 2.2 推荐调试设备

这个项目依赖摄像头和人体动作识别，因此更推荐使用：

- **Android 真机** 调试

不太推荐直接用普通模拟器做核心功能验证，原因是：

- 模拟器摄像头能力有限
- 人体姿态识别在模拟器里不容易稳定复现
- 即使应用能打开，也可能无法正确完成动作识别

建议准备一台：

- Android 7.0 及以上设备（项目 `minSdk = 24`）
- 带可用摄像头
- 已开启开发者模式和 USB 调试

## 3. 如何在 Android Studio 中启动项目

下面是一份从拿到源码到成功运行的完整流程。

### 3.1 获取源码

把项目源码拉到本地后，进入项目根目录。项目根目录下可以看到这些文件：

```text
app/
gradle/
build.gradle.kts
settings.gradle.kts
gradlew
gradlew.bat
```

其中：

- `app/` 是主应用模块
- `gradlew` / `gradlew.bat` 是项目自带的 Gradle 启动脚本
- `settings.gradle.kts`、`build.gradle.kts` 是 Gradle 配置文件

### 3.2 用 Android Studio 打开

1. 打开 Android Studio
2. 选择 **Open**
3. 选择本项目根目录：`aisports`
4. 等待 IDE 自动加载项目

### 3.3 首次打开时需要做的事

第一次打开项目时，Android Studio 通常会自动做下面几件事：

1. 识别 Gradle 配置
2. 下载项目依赖
3. 下载 Gradle Wrapper 指定的 Gradle 版本
4. 检查缺失的 Android SDK 组件

如果 IDE 右上角或底部出现提示，请按提示完成：

- `Trust Project` / 信任项目
- `Sync Now`
- 安装缺失的 SDK

### 3.4 等待 Gradle 同步完成

这个项目使用的是：

- **Gradle Wrapper**：`9.4.1`
- **Android Gradle Plugin**：`9.2.1`

因此第一次同步时可能会比较慢，这是正常现象。只要网络正常，等待完成即可。

### 3.5 连接手机并准备运行

如果你使用真机调试，请按下面步骤操作：

1. 手机进入开发者模式
2. 打开 **USB 调试**
3. 用数据线连接电脑
4. 手机上如果弹出“是否允许 USB 调试”，选择 **允许**
5. 在 Android Studio 顶部设备列表中确认已经识别到你的手机

### 3.6 运行项目

1. 在 Android Studio 顶部选择运行配置 `app`
2. 选择一个可用设备
3. 点击绿色三角按钮 **Run**

第一次安装成功后，应用会启动到首页。

## 4. 首次运行后你会看到什么

应用启动后，大致流程如下：

1. **请求相机权限**
   - 因为项目需要读取摄像头画面做人姿识别，所以第一次进入时会请求相机权限
   - 请点击 **允许**

2. **进入首页**
   - 首页会显示四个可训练入口和一个广播体操预览入口：
     - `开合跳`
     - `深蹲`
     - `跳绳`
     - `体感切水果`
     - `第八套广播体操`（页面预览）

3. **进入训练页后站到提示区域内**
   - 识别到你进入中间区域后，会进行 **3 秒倒计时**
   - 倒计时结束后开始正式训练

4. **动作识别**
   - 开合跳模式会根据你的动作状态自动计数
   - 深蹲模式会在完成下蹲并重新站立后计数
   - 跳绳模式会在双脚完成起跳并稳定落地后计数
   - 体感切水果模式会记录左右手切中数、横向/竖向/斜向划拉和最高连击

## 5. 命令行启动和构建

如果你不想完全依赖 Android Studio，也可以先在命令行里执行构建命令。

注意：下面命令以 **Windows PowerShell / CMD** 为例。

### 5.1 生成 Debug 包

在项目根目录执行：

```powershell
.\gradlew.bat assembleDebug
```

构建成功后，通常可以在类似下面的位置找到 APK：

```text
app\build\outputs\apk\debug\
```

### 5.2 运行单元测试

```powershell
.\gradlew.bat test
```

### 5.3 安装到已连接设备

如果本机已经正确安装 Android SDK、并且 `adb` 可用，可以执行：

```powershell
.\gradlew.bat installDebug
```

## 6. 项目结构说明

下面这些文件是最值得先看的：

- `app/src/main/java/com/example/aisports/MainActivity.kt`
  - 应用入口
- `app/src/main/java/com/example/aisports/AiSportsApp.kt`
  - 页面导航与运动项目路由
- `app/src/main/java/com/example/aisports/ui/BasicTrainingScreen.kt`
  - 基础运动的 CameraX、ML Kit、录像、动作计数和成绩提交
- `app/src/main/java/com/example/aisports/ui/FruitCutTrainingScreen.kt`
  - 体感切水果页面、3D 素材绘制和游戏流程
- `app/src/main/java/com/example/aisports/ui/FruitCutGameLogic.kt`
  - 手腕轨迹、方向分类、水果/炸弹碰撞、得分和连击逻辑
- `app/src/main/AndroidManifest.xml`
  - 应用权限与基础配置
- `app/build.gradle.kts`
  - Android 模块构建配置与依赖
- `gradle/libs.versions.toml`
  - 依赖版本统一管理

## 7. 常见问题排查

### 7.1 Android Studio 打不开或同步失败

优先检查下面几项：

- Android Studio 是否过旧
- 本机是否已安装 `Android SDK Platform 36`
- 网络是否正常，Gradle 依赖是否能下载
- Gradle / Kotlin 缓存是否异常

可以尝试：

1. 点击 `Sync Project with Gradle Files`
2. 等待重新同步
3. 如仍失败，再查看 IDE 的 `Build` / `Sync` 日志

### 7.2 提示 JDK 版本不合适

项目使用的是 **Java 11** 编译目标。最简单的处理方式是：

- 进入 Android Studio 的 Gradle 设置
- 将 Gradle JDK 切换到 Android Studio 自带的 JDK

### 7.3 应用能打开，但画面是黑的

先检查：

- 是否授予了相机权限
- 设备摄像头是否可用
- 是否在模拟器中运行

这个项目非常依赖真实摄像头输入，如果是在模拟器里出现黑屏，建议直接换真机测试。

### 7.4 应用安装了，但识别不到动作

可以从这些方面排查：

- 人是否完整站进屏幕指定区域
- 环境光线是否足够
- 摄像头是否正对全身
- 身体关键点是否能完整出现在画面中

### 7.5 第一次构建很慢

这是正常现象。因为第一次会下载：

- Gradle
- Android 依赖库
- ML Kit 相关依赖

后续再次构建通常会快很多。

## 8. 当前项目的关键运行配置

为了方便快速了解，这里列一下项目当前配置：

- `applicationId`: `com.example.aisports`
- `minSdk`: `24`
- `targetSdk`: `36`
- `compileSdk`: `36`
- `Java`: `11`
- `Gradle Wrapper`: `9.4.1`

## 9. 给新接手同学的建议

如果你是第一次维护这个项目，建议按下面顺序阅读代码：

1. 先看 `MainActivity.kt`，理解应用入口
2. 再看 `AiSportsApp.kt`，理解页面导航和项目路由
3. 接着看 `BasicTrainingScreen.kt`，理解相机、录像和成绩提交流程
4. 最后看 `FruitCutGameLogic.kt` 和 `FruitCutTrainingScreen.kt`，理解体感游戏判定与画面

这样会比较容易理解整个项目是怎么跑起来的。

---

如果只是想把项目先跑起来，最短路径就是：

1. 安装最新版 Android Studio
2. 安装 Android SDK 36
3. 用 Android Studio 打开项目
4. 等待 Gradle 同步完成
5. 连接一台 Android 真机
6. 点击 `Run`
7. 进入应用后允许相机权限

做到这一步，项目通常就能正常启动。

## 打包配置
别名：aisports-release
密钥库密码：AiSports_Rel_2026_K9m4Q7x2V8p6
密钥密码：AiSports_Rel_2026_K9m4Q7x2V8p6
类型：JKS
算法：RSA 4096 / SHA256withRSA
有效期：10000 天
