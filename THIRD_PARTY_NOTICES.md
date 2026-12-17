# 第三方组件

项目中的原创部分采用 [MIT](LICENSE)。下列组件、资源和移植部分遵循各自的许可证。保留适用的原作者声明和许可证。

## 移植与借鉴

- [CareerDesk](https://github.com/xinhuangcs/CareerDesk/tree/4306cfcce1609b0234ab3a6859cc299ca1206a45) 的申请标识归一化、编辑冲突时的备注合并逻辑已适配 Kotlin，见 [Integrations.kt](app/src/main/java/dev/career/desk/Integrations.kt)。[MIT 原文](third_party/CareerDesk-LICENSE)。
- [ai-job-search-cn](https://github.com/rockbenben/ai-job-search-cn/tree/aeb1494e4c0a51a36349f76f0091bfae4d687fff) 的公司名称归一化和薪资分档思路已适配月薪筛选。匹配结果不会直接决定邮件收件人。[MIT 原文](third_party/ai-job-search-cn-LICENSE)。

## 运行时与资源

| 组件 | 用途 | 许可证及原文 |
| --- | --- | --- |
| [AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) 的 Backdrop 1.0.0 | Compose 导航与操作层背景采样 | [Apache 2.0](third_party/AndroidLiquidGlass.txt) |
| [Lucide](https://github.com/lucide-icons/lucide) | 功能图标，安卓版本转换为矢量绘制资源 | [ISC 和来源声明](app/src/main/assets/licenses/Lucide.txt) |
| [Tesseract.js](https://github.com/naptha/tesseract.js)、[tesseract.js-core](https://github.com/naptha/tesseract.js-core)、[简体中文识别数据](https://github.com/tesseract-ocr/tessdata_fast) | 本机识别用户选取的截图 | [Apache 2.0 和打包声明](app/src/main/assets/licenses/) |
| [Noto Sans SC](https://github.com/notofonts/noto-cjk) | 网页导出 PDF 所用中文字体子集，已改名 | [SIL Open Font License 1.1](web/public/licenses/NotoSansSC.txt) |
| [Gradle Wrapper](https://github.com/gradle/gradle) | Android 构建 | [Apache 2.0](https://github.com/gradle/gradle/blob/v8.13.0/LICENSE) |

Android 依赖版本见 [根构建文件](build.gradle) 和 [App 配置](app/build.gradle)。网页的完整依赖树见 [锁文件](web/package-lock.json)。网页 OCR 运行文件的许可另附在 [web/public/licenses](web/public/licenses)。四城天际线为本项目制作。仓库未打包任何第三方求职客户端。
