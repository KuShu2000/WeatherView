# WeatherView / 天气视界

Android 原生天气应用（Kotlin + Jetpack Compose），温度单位固定为摄氏度（℃）。

## 当前功能
- 天空沉浸风背景：按天气与本地时段切换配色和氛围图标
- 城市搜索、当前气温/体感温度/湿度/气压
- 过去近 30 天逐小时历史天气查询（按日期选择）
- 未来逐小时天气预报
- 多城市收藏，本机保存
- 气温、湿度、气压曲线，可切换 24 小时和 30 天视图
- 前台每 30 分钟自动刷新当前选中城市；进入后台暂停，回到前台后重新计时；支持手动刷新
- 默认 Android 无衬线字体，并将排版语言设为简体中文（zh-CN），优先使用设备系统中文字体

## 生成可安装 APK（推荐：GitHub Actions 云端编译）
本工程已附带 `.github/workflows/build-apk.yml` 自动构建流程。当前 ChatGPT 执行环境没有 Android SDK / Gradle，因此不能在此直接编译或验证 APK；可按以下步骤在 GitHub 云端生成：

1. 在 GitHub 新建一个空仓库，例如 `WeatherView`。
2. 将本项目文件夹中的**全部内容**上传到仓库根目录（确保 `.github/workflows/build-apk.yml` 也上传）。
3. 打开仓库的 **Actions** 页面，选择 **Build WeatherView APK**。
4. 点击 **Run workflow**，等待任务完成并显示绿色成功标记。
5. 打开该次运行记录，在页面底部 **Artifacts** 区域下载 `WeatherView-debug-apk`。
6. 解压后得到 `app-debug.apk`，发送到 Android 手机并打开安装。首次安装可能需要允许该来源安装应用。

也可以把项目推送到 `main` 或 `master` 分支，工作流会在 push 后自动构建。

## 本地使用 Android Studio 构建
1. 安装 Android Studio 稳定版、JDK 17 和 Android SDK Platform 35。
2. 用 Android Studio 打开项目根目录 `WeatherView`，等待 Gradle 同步。
3. 选择 **Build > Build Bundle(s) / APK(s) > Build APK(s)**。
4. APK 通常位于 `app/build/outputs/apk/debug/app-debug.apk`。

## 版本与安装说明
- applicationId：`com.weatherview.app`
- versionName：`1.1.0`（versionCode：4）
- 当前云端工作流生成的是 **Debug APK**，用于个人安装测试；正式上架或广泛分发前应配置自己的签名密钥并构建 Release APK。
- 如果手机已安装同包名但由不同签名密钥签署的版本，可能需要先卸载旧版再安装。

## 数据来源与限制
使用 Open-Meteo Geocoding、Forecast 和 Archive API。历史归档数据可能存在发布延迟，近期历史数据也不一定是气象站现场实测。数据可用性受 API 覆盖范围、服务状态和网络影响。正式分发前请核对 Open-Meteo 当前服务条款、署名与使用限制。

自动刷新仅在应用处于前台时运行，不使用后台常驻服务；应用关闭后不会持续刷新。简体中文字体依赖 Android 系统字体回退，具体字形取决于设备 ROM。
