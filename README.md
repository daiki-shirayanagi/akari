# あかり

画面か背面ライトを、指でなぞって明るさを変えるAndroidアプリ。Android 13以降。権限も外部ライブラリも使いません。

- **画面**: 50%より上は、白い画面のまま端末の輝度を変えます。50%以下は輝度を最低にして、白を黒へ近づけます。
- **背面ライト**: 端末が対応する段数で明るさを変えます。一番下で消灯します。
- 開いている間は画面が消えません。別のアプリに移るとライトも消えます。

## ビルド

JDK 17以上と、Android SDKの `platforms;android-36`、`build-tools;36.0.0` が必要です。

```sh
ANDROID_HOME=/path/to/sdk ./build.sh
```

`key.jks` がなければ署名鍵を新しく作ります。同じ鍵で署名したAPKでないと上書き更新できません。

## GitHub Actions

`main` へのpushごとにAPKをビルドし、実行結果のArtifactsに `akari` として置きます。`v1.1` のようなタグをpushするか、GitHubの画面でそのタグのReleaseを作ると、ReleasesにAPKを公開します。

毎回同じ鍵で署名するには、`base64 -w0 key.jks` の出力を、Secret `KEYSTORE_BASE64` に登録します。未登録のときは使い捨ての鍵で署名し、タグのビルドは失敗します。
