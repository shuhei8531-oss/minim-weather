# MiniM Weather

黒とゴールドで統一した、シンプルな Android 向け天気アプリです。自作 Android OS「MiniM OS」の標準アプリとして作りました。

## できること

- 現在の天気、気温、体感温度
- 12時間ぶんの1時間ごとの予報（横スクロール）
- 7日間の予報
- UV指数
- 日の出・日の入り
- 湿度と風
- 地名の検索（ひらがな1文字から候補が出ます。全国1,914市区町村のデータをアプリに内蔵）
- 現在地の天気
- ホーム画面ウィジェット（小 2×2 / 横長 4×2）。30分ごとに自動更新、アプリを開いたときにも更新

## インストール

[Releases](../../releases) から `MiniM-Weather-1.1.0.apk` をダウンロードして、スマホで開いてください。
初めての場合は「提供元不明のアプリ」のインストールを許可する必要があります。

- 対応: Android 6.0 以上

## 権限について

| 権限 | 使い道 |
| --- | --- |
| インターネット | 天気データの取得 |
| 位置情報 | 現在地の天気を表示するときだけ使います。天気データを取得するために緯度・経度を Open-Meteo に送る以外は、保存も送信もしません |

## ビルド方法

Ubuntu の `aapt`、`android-sdk-platform-23`、`javac`、`dalvik-exchange`、`zipalign`、`apksigner` を使います。

```bash
export KEYSTORE=/path/to/your.keystore
export KEYPASS=your-password
bash build.sh
```

## クレジット

- 天気データ: [Open-Meteo.com](https://open-meteo.com/)（CC BY 4.0）
- 地名データ: [Geolonia 住所データ](https://github.com/geolonia/japanese-addresses)（CC BY 4.0）を加工して使用
- フォント: [Zen Dots](https://github.com/googlefonts/zen-dots)、[Zen Kaku Gothic New](https://github.com/googlefonts/zen-kakugothic)（SIL Open Font License 1.1。ライセンス文は `assets/` にあります）

## ライセンス

ソースコードは MIT License です。データとフォントは、それぞれ上記のライセンスに従います。
