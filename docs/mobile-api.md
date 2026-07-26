# 学生移动端接口文档

更新时间：2026-07-25

本文档面向学生移动端联调，描述当前已开放的 3 个接口：

1. 获取 COS 上传签名
2. 提交运动记录
3. 查询运动项目排行榜

## 1. 通用约定

- 生产环境基础地址：`http://backend-aisports.azhihui.top`
- 接口前缀：`/api/mobile`
- 请求与响应格式：`application/json; charset=utf-8`
- 当前移动端接口免登录。
- 时间字段使用 ISO 8601 UTC 格式；排行榜的今日、本周、本月边界按 `Asia/Shanghai` 计算。
- 媒体访问域名统一为 `https://ai-sports-cos.azhihui.top`，不要自行拼接腾讯云默认域名。
- 失败响应统一包含 `success: false` 和中文 `message`。

推荐调用流程：

1. 获取上传签名。
2. 使用临时密钥将视频直传腾讯云 COS。
3. 使用签名接口返回的 `fileUrl` 提交运动记录。
4. 按运动项目、时间范围和可选预设时长查询排行榜。

## 2. 获取 COS 上传签名

### 请求

```http
POST /api/mobile/upload/sign
Content-Type: application/json
```

请求体可为空：

```json
{}
```

推荐传入文件信息：

```json
{
  "fileName": "jump-rope.mp4",
  "fileType": "video/mp4",
  "sportCode": "jump_rope",
  "mediaType": "video"
}
```

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `fileName` | string | 否 | 原始文件名，用于生成 COS 对象键；特殊字符会被替换 |
| `fileType` | string | 否 | MIME 类型提示，如 `video/mp4` |
| `sportCode` | string | 否 | 项目编码；未传时对象路径使用 `general` |
| `mediaType` | string | 否 | `video` 或 `image`，默认 `video` |

### 成功响应

```json
{
  "success": true,
  "bucket": "ai-sports-media-1300559934",
  "region": "ap-shanghai",
  "key": "sports/jump_rope/2026/07/25/1784975359393-jump-rope.mp4",
  "fileUrl": "https://ai-sports-cos.azhihui.top/sports/jump_rope/2026/07/25/1784975359393-jump-rope.mp4",
  "startTime": 1784975359,
  "expiredTime": 1784977159,
  "credentials": {
    "tmpSecretId": "AKIDxxxxxxxx",
    "tmpSecretKey": "xxxxxxxx",
    "sessionToken": "xxxxxxxx"
  }
}
```

| 字段 | 说明 |
| --- | --- |
| `bucket` | COS 存储桶完整名称 |
| `region` | COS 地域 |
| `key` | 本次上传唯一允许写入的对象键 |
| `fileUrl` | 上传完成后的 CDN 地址；提交记录时直接使用此值 |
| `startTime` | 临时密钥生效时间，Unix 秒 |
| `expiredTime` | 临时密钥过期时间，Unix 秒；当前有效期约 30 分钟 |
| `credentials` | COS 临时密钥，只用于当前签发范围内的上传 |

### 上传要求

- 使用响应中的 `bucket`、`region`、`key` 和 `credentials` 直传 COS。
- 上传对象键必须原样使用 `key`，不要增加 `/` 或自行更换目录。
- 上传成功后保存 `fileUrl`；它已经是可访问的 CDN 地址。
- 临时密钥不得写入日志或长期存储，过期后重新申请。

Android 使用腾讯云 COS SDK 时，临时凭证映射如下：

```kotlin
val credentials = SessionQCloudCredentials(
    sign.credentials.tmpSecretId,
    sign.credentials.tmpSecretKey,
    sign.credentials.sessionToken,
    sign.startTime,
    sign.expiredTime
)

val uploadRequest = UploadRequest(
    sign.bucket,
    sign.key,
    localVideoPath
)
```

### cURL 示例

```bash
curl -X POST "http://backend-aisports.azhihui.top/api/mobile/upload/sign" \
  -H "Content-Type: application/json" \
  -d '{"fileName":"jump-rope.mp4","fileType":"video/mp4","sportCode":"jump_rope","mediaType":"video"}'
```

## 3. 提交运动记录

### 请求

```http
POST /api/mobile/records
Content-Type: application/json
```

### 预设时长模式

```json
{
  "studentNo": "S2026001",
  "sportCode": "jump_rope",
  "scoreValue": 120,
  "durationSeconds": 60,
  "fileUrl": "https://ai-sports-cos.azhihui.top/sports/jump_rope/2026/07/25/1784975359393-jump-rope.mp4",
  "rankEnabled": true,
  "isFreeMode": false
}
```

预设时长模式规则：

- `scoreValue` 和 `fileUrl` 必填。
- `durationSeconds` 应传该项目已配置的预设秒数。
- 未传 `durationSeconds` 时，后端使用该项目第一个预设时长；建议移动端显式传值。
- 记录可进入“全部时长”榜和对应的具体时长榜。

### 自由时长模式

有成绩、可参与全部时长榜：

```json
{
  "studentNo": "S2026001",
  "sportCode": "jump_rope",
  "scoreValue": 86,
  "durationSeconds": 77,
  "fileUrl": "https://ai-sports-cos.azhihui.top/sports/jump_rope/2026/07/25/1784975359393-jump-rope.mp4",
  "rankEnabled": true,
  "isFreeMode": true
}
```

仅记录运动时长、不参与排行榜：

```json
{
  "studentNo": "S2026001",
  "sportCode": "jump_rope",
  "durationSeconds": 77,
  "isFreeMode": true
}
```

自由时长模式规则：

- `durationSeconds` 必填，允许任意正整数秒。
- `scoreValue` 和 `fileUrl` 可不传。
- 未传 `scoreValue` 时，后端保存为 `0`，并强制不参与排行榜。
- 有成绩且允许排名时，只进入该项目“全部时长”榜，不进入具体预设时长榜。

### 请求字段

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `studentNo` | string | 是 | 已启用学生的学号 |
| `sportCode` | string | 是 | 已启用运动项目的编码 |
| `scoreValue` | number | 条件必填 | 成绩，必须大于等于 `0`；预设模式必填，自由模式可选 |
| `scoreUnit` | string | 否 | 兼容字段；后端始终使用运动项目配置的计分单位 |
| `durationSeconds` | integer | 条件必填 | 正整数秒；自由模式必填，预设模式不传时使用首个预设值 |
| `fileUrl` | string | 条件必填 | 完整视频 URL；预设模式必填，自由模式可选 |
| `rankEnabled` | boolean | 否 | 是否参与排行榜，默认 `true` |
| `isFreeMode` | boolean | 否 | 是否为自由时长，默认 `false` |

学生姓名、学校和班级不由移动端传入。后端会根据 `studentNo` 查询学生档案并自动保存快照，防止客户端篡改归属信息。

### 成功响应

```json
{
  "success": true,
  "recordId": 12,
  "recordNo": "REC1784975359393",
  "aiStatus": "done"
}
```

`aiStatus` 可能值：

| 值 | 中文含义 | 说明 |
| --- | --- | --- |
| `none` | 未分析 | 项目未启用 AI、未配置模型服务或没有视频 |
| `pending` | 等待分析 | 已进入分析流程，暂未完成 |
| `processing` | 分析中 | 大模型正在处理 |
| `done` | 已完成 | 已保存 AI 分析结果 |
| `failed` | 分析失败 | 分析调用或结果解析失败 |

### 常见失败响应

```json
{
  "success": false,
  "message": "请选择该项目已配置的运动时长"
}
```

| HTTP 状态码 | 场景 |
| --- | --- |
| `400` | 字段格式错误、缺少必要字段、时长不合法或项目未配置时长 |
| `404` | 学号不存在或运动项目不存在 |
| `500` | 数据保存、COS 或 AI 服务处理异常 |

### cURL 示例

```bash
curl -X POST "http://backend-aisports.azhihui.top/api/mobile/records" \
  -H "Content-Type: application/json" \
  -d '{"studentNo":"S2026001","sportCode":"jump_rope","scoreValue":120,"durationSeconds":60,"fileUrl":"https://ai-sports-cos.azhihui.top/sports/jump_rope/2026/07/25/demo.mp4","isFreeMode":false}'
```

## 4. 查询排行榜

### 请求

```http
GET /api/mobile/leaderboard?sportCode=jump_rope&period=week&durationSeconds=60&limit=20
```

排行榜按单个运动项目跨全部学校汇总。

| 查询参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `sportCode` | string | 是 | 已启用运动项目编码 |
| `period` | string | 否 | `total`、`today`、`week`、`month`，默认 `total` |
| `durationSeconds` | integer | 否 | 该项目已配置的预设时长；传入后只查询对应时长且排除自由时长 |
| `limit` | integer | 否 | 返回数量，范围 `1`～`100`，默认 `20` |

时间范围说明：

- `total`：总榜，不限制提交时间。
- `today`：上海时区当天 00:00 至当前时间。
- `week`：上海时区本周一 00:00 至当前时间。
- `month`：上海时区本月 1 日 00:00 至当前时间。

时长规则：

- 不传 `durationSeconds`：查询“全部时长”榜，包含符合排名条件的自由时长记录。
- 传入 `durationSeconds`：必须是项目配置的预设秒数，并排除所有自由时长记录。

排序规则：成绩从高到低；成绩相同时，较早提交的记录排名靠前。

### 成功响应

```json
{
  "success": true,
  "sportCode": "jump_rope",
  "period": "week",
  "durationSeconds": 60,
  "items": [
    {
      "rankNo": 1,
      "recordId": 18,
      "studentName": "张同学",
      "sportCode": "jump_rope",
      "sportName": "跳绳",
      "scoreValue": 180,
      "scoreUnit": "次",
      "durationSeconds": 60,
      "isFreeMode": false,
      "submittedAt": "2026-07-25T03:20:15.000Z"
    }
  ]
}
```

查询“全部时长”榜时，响应中的顶层 `durationSeconds` 为 `null`。

### 常见失败响应

| HTTP 状态码 | 场景 |
| --- | --- |
| `400` | 缺少 `sportCode`、时间范围错误、数量越界或时长不是项目预设值 |
| `404` | 运动项目不存在或已停用 |

### cURL 示例

```bash
# 项目总榜（全部时长）
curl "http://backend-aisports.azhihui.top/api/mobile/leaderboard?sportCode=jump_rope&period=total"

# 项目本周 60 秒榜
curl "http://backend-aisports.azhihui.top/api/mobile/leaderboard?sportCode=jump_rope&period=week&durationSeconds=60&limit=20"
```

## 5. 完整联调示例

```text
1. POST /api/mobile/upload/sign
   请求：文件名、MIME 类型、项目编码
   返回：bucket、region、key、credentials、fileUrl

2. 使用返回的临时密钥和 key 直传 COS
   上传成功后保留签名接口返回的 fileUrl

3. POST /api/mobile/records
   请求：studentNo、sportCode、成绩、时长、fileUrl
   返回：recordId、recordNo、aiStatus

4. GET /api/mobile/leaderboard
   请求：sportCode、period、可选 durationSeconds、limit
   返回：当前项目排行榜 items
```

## 6. 服务端代码位置

- 上传签名：`app/api/mobile/upload/sign/route.ts`
- 运动记录：`app/api/mobile/records/route.ts`
- 排行榜：`app/api/mobile/leaderboard/route.ts`
- COS 服务：`lib/services/cos.ts`
- 时长及时间范围规则：`lib/sport-record.ts`
