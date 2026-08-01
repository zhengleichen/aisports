# 学生移动端接口文档

更新时间：2026-08-02

本文档面向学生移动端联调，描述当前已开放的 7 个接口：

1. 获取 COS 上传签名
2. 提交运动记录
3. 查询运动记录列表
4. 查看运动记录详情
5. 查询运动项目排行榜
6. 查询每周运动之星
7. 根据学校编号查询学生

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
4. 查询学生运动记录列表，进入详情查看 AI 分析结果。
5. 按运动项目、时间范围、榜单维度与范围查询排行榜。
6. 按学校和班级查询每周之星。

## 2. 获取 COS 上传签名

### 请求

```http
POST /api/mobile/upload/sign
Content-Type: application/json
```

请求体：

```json
{
  "fileName": "jump-rope.mp4",
  "sportCode": "jump_rope"
}
```

| 字段 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `fileName` | string | 是 | 原始文件名，用于生成 COS 对象键；最长 200 个字符 |
| `fileType` | string | 否 | MIME 类型，如 `video/mp4`；传入时会校验与扩展名是否匹配 |
| `fileSize` | integer | 否 | 文件字节数；传入时视频最大 200MB，图片最大 10MB |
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
- 视频仅支持 MP4、MOV、WebM、M4V，最大 200MB；图片仅支持 JPG、PNG、WebP，最大 10MB。
- 若传入 `fileType`，则必须与文件扩展名匹配，否则返回 HTTP 400。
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
  -d '{"fileName":"jump-rope.mp4","fileType":"video/mp4","fileSize":52428800,"sportCode":"jump_rope","mediaType":"video"}'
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

- `scoreValue` 必填。
- `fileUrl` 可选；提交后可进行 AI 分析。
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
| `fileUrl` | string | 否 | 完整视频 URL；提交后可进行 AI 分析 |
| `rankEnabled` | boolean | 否 | 是否参与排行榜，默认 `true` |
| `isFreeMode` | boolean | 否 | 是否为自由时长，默认 `false` |

学生姓名、学校和班级不由移动端传入。后端会根据 `studentNo` 查询学生档案并自动保存快照，防止客户端篡改归属信息。

### 成功响应

```json
{
  "success": true,
  "recordId": 12,
  "recordNo": "REC1784975359393",
  "aiStatus": "pending"
}
```

接口创建记录后立即返回；如果项目支持 AI 且已配置视频与模型服务，返回 `pending`，实际分析在响应结束后异步执行。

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
| `400` | 字段格式错误、缺少必要字段、媒体地址不属于系统 CDN、时长不合法或项目未配置时长 |
| `404` | 学号不存在或运动项目不存在 |
| `500` | 数据保存、COS 或 AI 服务处理异常 |

### cURL 示例

```bash
curl -X POST "http://backend-aisports.azhihui.top/api/mobile/records" \
  -H "Content-Type: application/json" \
  -d '{"studentNo":"S2026001","sportCode":"jump_rope","scoreValue":120,"durationSeconds":60,"fileUrl":"https://ai-sports-cos.azhihui.top/sports/jump_rope/2026/07/25/demo.mp4","isFreeMode":false}'
```

### 删除运动记录

```http
DELETE /api/mobile/records?recordId=12&studentNo=S2026001
```

| 查询参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `recordId` | integer | 是 | 成绩记录 ID |
| `studentNo` | string | 是 | 学号；用于校验记录归属 |

成功响应：

```json
{
  "success": true,
  "recordId": 12
}
```

常见失败响应：

| HTTP 状态码 | 场景 |
| --- | --- |
| `400` | 参数缺失或格式错误 |
| `403` | 学号与记录不匹配，无权删除 |
| `404` | 记录不存在 |

## 4. 查询运动记录列表

### 请求

```http
GET /api/mobile/records?studentNo=S2026001&sportCode=jump_rope&startTime=2026-07-01&endTime=2026-07-31&aiStatus=done&page=1&pageSize=10
```

按学号查询该学生的运动记录，按提交时间倒序分页返回。

| 查询参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `studentNo` | string | 是 | 已启用学生的学号 |
| `sportCode` | string | 否 | 运动项目编码，用于筛选单个项目 |
| `startTime` | string | 否 | 起始时间；支持 `YYYY-MM-DD`（自动补齐为当天 00:00:00）或 ISO 8601 |
| `endTime` | string | 否 | 结束时间；支持 `YYYY-MM-DD`（自动补齐为当天 23:59:59）或 ISO 8601 |
| `aiStatus` | string | 否 | AI 状态筛选，取值同 `aiStatus` 枚举 |
| `page` | integer | 否 | 页码，从 `1` 开始，默认 `1` |
| `pageSize` | integer | 否 | 每页数量，范围 `1`～`50`，默认 `10` |

说明：

- 时间参数格式非法时会被忽略，不会报错。
- 每条记录只返回第一个视频地址；无视频时 `videoUrl` 为 `null`。

### 成功响应

```json
{
  "success": true,
  "total": 24,
  "page": 1,
  "pageSize": 10,
  "items": [
    {
      "id": 12,
      "recordNo": "REC1784975359393",
      "sportCode": "jump_rope",
      "sportName": "跳绳",
      "categoryCode": "count",
      "scoreValue": 120,
      "scoreUnit": "次",
      "durationSeconds": 60,
      "isFreeMode": false,
      "rankEnabled": true,
      "aiStatus": "done",
      "sourceType": "user",
      "videoUrl": "https://ai-sports-cos.azhihui.top/sports/jump_rope/2026/07/25/demo.mp4",
      "submittedAt": "2026-08-01T03:20:15.000Z"
    }
  ]
}
```

| 字段 | 说明 |
| --- | --- |
| `total` | 满足筛选条件的记录总数 |
| `id` | 记录 ID，用于查询详情或删除 |
| `categoryCode` | 项目分类编码，如 `count`（次类） |
| `sourceType` | 记录来源，移动端提交为 `user` |
| `videoUrl` | 视频 CDN 地址，可能为 `null` |

### 常见失败响应

| HTTP 状态码 | 场景 |
| --- | --- |
| `400` | `studentNo` 缺失、`page` / `pageSize` 格式错误或超出范围 |
| `404` | 学号不存在或学生已停用 |

### cURL 示例

```bash
# 查询最近 10 条记录
curl "http://backend-aisports.azhihui.top/api/mobile/records?studentNo=S2026001"

# 按项目和时间范围查询
curl "http://backend-aisports.azhihui.top/api/mobile/records?studentNo=S2026001&sportCode=jump_rope&startTime=2026-07-01&endTime=2026-07-31&page=1&pageSize=20"
```

## 5. 查看运动记录详情

### 请求

```http
GET /api/mobile/records/12?studentNo=S2026001
```

| 参数 | 位置 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- | --- |
| `id` | 路径 | integer | 是 | 运动记录 ID，取列表接口返回的 `id` |
| `studentNo` | 查询 | string | 是 | 学号；用于校验记录归属，非本人记录返回 `404` |

详情接口在列表字段基础上，额外返回媒体列表与 AI 分析结果（含各项指标）。

### 成功响应

```json
{
  "success": true,
  "data": {
    "id": 12,
    "recordNo": "REC1784975359393",
    "studentName": "张同学",
    "sport": {
      "sportCode": "jump_rope",
      "sportName": "跳绳",
      "categoryCode": "count",
      "scoreUnit": "次"
    },
    "scoreValue": 120,
    "scoreUnit": "次",
    "durationSeconds": 60,
    "isFreeMode": false,
    "rankEnabled": true,
    "aiStatus": "done",
    "sourceType": "user",
    "submittedAt": "2026-08-01T03:20:15.000Z",
    "media": [
      {
        "id": 5,
        "mediaType": "video",
        "fileUrl": "https://ai-sports-cos.azhihui.top/sports/jump_rope/2026/07/25/demo.mp4",
        "fileName": "jump-rope.mp4",
        "fileSize": 52428800,
        "mimeType": "video/mp4"
      }
    ],
    "aiAnalysis": {
      "analysisStatus": "done",
      "totalScore": 88,
      "standardMatchRate": 0.92,
      "improvementCount": 2,
      "modelName": "qwen-vl-max",
      "modelVersion": "2026-05",
      "summary": "整体动作规范，注意手腕发力节奏。",
      "analyzedAt": "2026-08-01T03:21:02.000Z",
      "metrics": [
        {
          "metricCode": "rhythm",
          "metricName": "节奏稳定性",
          "userValue": "偏快",
          "standardValue": "均匀",
          "scoreValue": 80,
          "statusCode": "warning",
          "advice": "保持匀速摆动手腕"
        }
      ]
    }
  }
}
```

| 字段 | 说明 |
| --- | --- |
| `studentName` | 提交时保存的学生姓名快照 |
| `media` | 该记录的全部媒体文件列表，可能为空数组 |
| `aiAnalysis` | AI 分析结果；未分析或分析未完成时为 `null` |
| `aiAnalysis.metrics` | 各项指标明细，按配置顺序返回 |

### 常见失败响应

| HTTP 状态码 | 场景 |
| --- | --- |
| `400` | 记录 ID 非正整数、缺少 `studentNo` |
| `404` | 学号不存在、记录不存在或记录不属于该学生 |

### cURL 示例

```bash
curl "http://backend-aisports.azhihui.top/api/mobile/records/12?studentNo=S2026001"
```

## 6. 查询排行榜

### 请求

```http
GET /api/mobile/leaderboard?sportCode=jump_rope&period=week&metric=total&scope=class&schoolCode=SCH001&classId=12&limit=20
```

排行榜按单个运动项目、单个学校聚合统计，支持切换总数榜 / 个数榜，以及本班 / 全校范围。

| 查询参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `sportCode` | string | 是 | 已启用运动项目编码 |
| `period` | string | 否 | `today`、`week`、`month`、`total`，默认 `week` |
| `metric` | string | 否 | `total` 或 `count`，默认 `total` |
| `scope` | string | 否 | `class` 或 `school`，默认 `school` |
| `schoolCode` | string | 是 | 学校编号；排行榜始终在单个学校范围内统计 |
| `classId` | integer | 条件必填 | 班级 ID；当 `scope=class` 时必填 |
| `limit` | integer | 否 | 返回数量，范围 `1`～`100`，默认 `20` |

时间范围说明：

- `today`：上海时区当天 00:00 至当前时间。
- `week`：上海时区本周一 00:00 至当前时间。
- `month`：上海时区本月 1 日 00:00 至当前时间。
- `total`：总榜，不限制提交时间。

榜单口径说明：

- `metric=total`：按学生在时间范围内的 `sum(scoreValue)` 排名。
- `metric=count`：按学生在时间范围内的 `max(scoreValue)` 排名，即单次最高运动个数榜。
- 榜单按学生聚合，不再是单条记录榜。

范围筛选规则：

- `scope=school`：统计学校范围内全部班级数据。
- `scope=class`：只统计指定班级数据，必须同时传 `classId`。
- 传入 `classId` 时，后端会校验班级是否属于该学校。

排序规则：

- 总数榜：`sum(scoreValue)` 降序，其次按 `max(scoreValue)`、记录数、时间排序。
- 个数榜：`max(scoreValue)` 降序，其次按累计总数、记录数、时间排序。

### 成功响应

```json
{
  "success": true,
  "sportCode": "jump_rope",
  "sportName": "跳绳",
  "period": "week",
  "metric": "total",
  "scope": "class",
  "schoolCode": "SCH001",
  "classId": 12,
  "items": [
    {
      "rankNo": 1,
      "studentId": 18,
      "studentName": "张同学",
      "classId": 12,
      "className": "三年级1班",
      "metric": "total",
      "metricLabel": "总数",
      "metricValue": 180,
      "totalValue": 180,
      "maxScoreValue": 52,
      "recordCount": 4,
      "scoreUnit": "次",
      "latestSubmittedAt": "2026-08-01T03:20:15.000Z"
    }
  ]
}
```

返回字段说明：

| 字段 | 说明 |
| --- | --- |
| `metricValue` | 当前榜单主值；总数榜时为累计总数，个数榜时为单次最高个数 |
| `totalValue` | 该学生时间范围内累计运动总数 |
| `maxScoreValue` | 该学生时间范围内单次最高运动个数 |
| `recordCount` | 参与统计的有效记录数量 |
| `latestSubmittedAt` | 最近一次运动记录时间 |

### 常见失败响应

| HTTP 状态码 | 场景 |
| --- | --- |
| `400` | 缺少 `sportCode` / `schoolCode`、时间范围错误、`scope=class` 未传 `classId`、班级不属于该学校 |
| `404` | 学校、班级或运动项目不存在或已停用 |

### cURL 示例

```bash
# 本周总数本班榜
curl "http://backend-aisports.azhihui.top/api/mobile/leaderboard?sportCode=jump_rope&period=week&metric=total&scope=class&schoolCode=SCH001&classId=12"

# 本月个数全校榜
curl "http://backend-aisports.azhihui.top/api/mobile/leaderboard?sportCode=jump_rope&period=month&metric=count&scope=school&schoolCode=SCH001&limit=20"
```

## 7. 查询每周运动之星

### 请求

```http
GET /api/mobile/weekly-stars?schoolCode=SCH001&classId=12&weekStart=2026-07-28
```

| 查询参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `schoolCode` | string | 是 | 已启用学校的唯一编码 |
| `classId` | integer | 否 | 班级 ID；不传时默认返回当前学校下首个有结果的班级 |
| `weekStart` | string | 否 | 周开始日期，格式 `YYYY-MM-DD`；不传时默认最近一周 |

规则说明：

- 接口按自然周返回结果，周一到周日。
- 当前一期按“次”类项目集合进行评选。
- 若该周尚未结算，服务端会先自动结算再返回结果。

### 成功响应

```json
{
  "success": true,
  "schoolCode": "SCH001",
  "classId": 12,
  "weekStart": "2026-07-28",
  "weekEnd": "2026-08-03",
  "classStars": [
    {
      "tagCode": "score_star",
      "tagLabel": "得分之星",
      "studentId": 18,
      "studentName": "张同学",
      "classId": 12,
      "className": "三年级1班",
      "value": 180,
      "slogan": "本周运动个数总和最高",
      "competitionScore": 12.5
    }
  ],
  "campusStars": [
    {
      "rankNo": 1,
      "studentId": 18,
      "studentName": "张同学",
      "classId": 12,
      "className": "三年级1班",
      "sourceTagCode": "score_star",
      "sourceTagLabel": "得分之星",
      "value": 180,
      "competitionScore": 12.5
    }
  ]
}
```

### 常见失败响应

| HTTP 状态码 | 场景 |
| --- | --- |
| `400` | 参数格式错误 |
| `404` | 学校或班级不存在、已停用 |

### cURL 示例

```bash
curl "http://backend-aisports.azhihui.top/api/mobile/weekly-stars?schoolCode=SCH001&classId=12"
```

## 8. 根据学校编号查询学生

### 请求

```http
GET /api/mobile/students?schoolCode=SCH001
```

| 查询参数 | 类型 | 必填 | 说明 |
| --- | --- | --- | --- |
| `schoolCode` | string | 是 | 已启用学校的唯一编码 |

### 成功响应

```json
{
  "success": true,
  "schoolCode": "SCH001",
  "schoolName": "某某学校",
  "total": 50,
  "items": [
    {
      "id": 1,
      "studentNo": "2024001",
      "studentName": "张三",
      "gender": "男",
      "classId": 1,
      "className": "1班",
      "gradeName": "一年级"
    }
  ]
}
```

| 字段 | 说明 |
| --- | --- |
| `id` | 学生记录 ID |
| `studentNo` | 学号 |
| `studentName` | 姓名 |
| `gender` | 性别（男/女），可能为空 |
| `classId` | 班级 ID |
| `className` | 班级名称 |
| `gradeName` | 年级名称，可能为空 |

排序规则：按班级 → 学号升序。

### 常见失败响应

| HTTP 状态码 | 场景 |
| --- | --- |
| `400` | 缺少 `schoolCode` 参数 |
| `404` | 学校不存在或已停用 |

### cURL 示例

```bash
curl "http://backend-aisports.azhihui.top/api/mobile/students?schoolCode=SCH001"
```

## 9. 完整联调示例

```text
1. POST /api/mobile/upload/sign
   请求：文件名、MIME 类型、项目编码
   返回：bucket、region、key、credentials、fileUrl

2. 使用返回的临时密钥和 key 直传 COS
   上传成功后保留签名接口返回的 fileUrl

3. POST /api/mobile/records
   请求：studentNo、sportCode、成绩、时长、fileUrl
   返回：recordId、recordNo、aiStatus

4. GET /api/mobile/records
   请求：studentNo、可选 sportCode、时间范围、分页
   返回：total 与记录列表 items

5. GET /api/mobile/records/{id}
   请求：路径 id、查询 studentNo
   返回：记录详情、媒体列表、AI 分析结果

6. GET /api/mobile/leaderboard
   请求：sportCode、schoolCode、period、metric、scope、可选 classId
   返回：当前项目排行榜 items

7. GET /api/mobile/weekly-stars
   请求：schoolCode、可选 classId、weekStart
   返回：班级之星、校园之星
```

## 10. 服务端代码位置

- 上传签名：`app/api/mobile/upload/sign/route.ts`
- 运动记录（提交 / 列表 / 删除）：`app/api/mobile/records/route.ts`
- 运动记录详情：`app/api/mobile/records/[id]/route.ts`
- 排行榜：`app/api/mobile/leaderboard/route.ts`
- 每周之星：`app/api/mobile/weekly-stars/route.ts`
- 查询学生：`app/api/mobile/students/route.ts`
- COS 服务：`lib/services/cos.ts`
- 时间范围规则：`lib/sport-record.ts`
- 榜单聚合：`lib/leaderboard.ts`
- 每周之星结算：`lib/weekly-stars.ts`
