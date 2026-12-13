# 主题格式 (Theme JSON)

Xed Lite 的主题是一个 JSON 对象。在应用内 `⚙ → 外观 → 导入主题（粘贴 JSON）` 里粘贴即可，
导入后主题会立即出现在主题列表中并被选中。

## 完整字段

```json
{
  "id": "midnight-ocean",
  "name": "午夜海洋",
  "dark": true,
  "colors": {
    "background": "#0D1117",
    "sidebar": "#161B22",
    "panel": "#161B22",
    "tabActive": "#0D1117",
    "tabInactive": "#010409",
    "border": "#30363D",
    "text": "#E6EDF3",
    "textMuted": "#8B949E",
    "accent": "#1F6FEB",
    "currentLine": "#161B22",
    "selection": "#264F78",
    "caret": "#E6EDF3",
    "gutterText": "#6E7681",
    "error": "#F85149",
    "warning": "#D29922",
    "keyword": "#FF7B72",
    "comment": "#8B949E",
    "string": "#A5D6FF",
    "number": "#79C0FF"
  },
  "backdrop": {
    "type": "image",
    "path": "/sdcard/Pictures/wallpaper.jpg",
    "dim": 0.6
  }
}
```

| 字段 | 必填 | 说明 |
|---|---|---|
| `id` | 否 | 主题唯一标识，缺省时按内容哈希生成 |
| `name` | 否 | 设置页显示的名称 |
| `dark` | 否 | 是否深色（决定状态栏图标明暗），默认 `true` |
| `colors` | 否 | 缺失的颜色自动回退到 VS Code Dark+ 对应值 |
| `backdrop` | 否 | 背景图片/视频，不写则纯色 |

### colors 槽位

`background` `sidebar` `panel` `tabActive` `tabInactive` `border` `text` `textMuted`
`accent` `currentLine` `selection` `caret` `gutterText` `error` `warning`
`keyword` `comment` `string` `number`

颜色支持 `#RRGGBB` 或 `#AARRGGBB`。

### backdrop 背景

| 字段 | 说明 |
|---|---|
| `type` | `image` / `video` / `none` |
| `path` | 本地绝对路径。需要「所有文件访问权限」才能读到共享存储 |
| `dim` | 黑色遮罩浓度，`0`（无）~ `1`（全黑），默认 `0.55` |

- **图片**：`BitmapFactory` 解码，`ContentScale.Crop` 铺满
- **视频**：系统 `VideoView` 循环静音播放，零额外依赖
- 只要 `backdrop` 生效，代码区背景自动降到 **82% 不透明度**，让媒体透出来

## 只改配色、不要背景

删掉 `backdrop` 字段即可。

## 亮色主题示例

```json
{
  "id": "paper",
  "name": "纸张",
  "dark": false,
  "colors": {
    "background": "#FBFBF7",
    "sidebar": "#F3F2EC",
    "panel": "#EFEEE8",
    "text": "#2B2B2B",
    "textMuted": "#7A776E",
    "accent": "#3B6EA5",
    "keyword": "#A626A4",
    "string": "#50A14F",
    "comment": "#A0A1A7",
    "number": "#986801"
  }
}
```

## 已知限制

- 主题列表按导入顺序追加，没有删除入口（重启后自定义主题会丢失，因为未持久化）
- `path` 不支持 `content://` URI，只能用文件系统绝对路径
- 视频背景会持续解码，耗电比图片高
