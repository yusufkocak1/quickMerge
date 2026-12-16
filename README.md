# QuickMerge

Bitbucket pull request'lerini telefondan görmek, incelemek, onaylamak ve yeni PR açmak için Android uygulaması.

<p>
<img src="docs/screenshots/03-inbox.png" width="200">
<img src="docs/screenshots/05-pr-overview.png" width="200">
<img src="docs/screenshots/06-pr-files.png" width="200">
<img src="docs/screenshots/09-network.png" width="200">
</p>

## Özellikler

- **Bitbucket Server / Data Center** (şirket içi) ve **Bitbucket Cloud** desteği
- Gelen kutusu: sizden review bekleyen PR'lar ve sizin açtığınız PR'lar
- PR detayı: açıklama, inceleyenler, merge koşulları (veto/çakışma)
- Diff görüntüleyici; satıra dokunarak **satır içi yorum**, yorumlara yanıt
- **Onayla / Değişiklik iste / Geri al**, **Merge**, **Decline**
- **Yeni PR açma**: repo, kaynak/hedef branch, başlık (branch adından otomatik), açıklama, inceleyenler
- **Uygulama kilidi**: açılışta ve arka plandan dönüşte parmak izi, yüz tanıma veya telefonun PIN/desen/şifresi
- Token ve gizli bilgiler Android Keystore (AES-GCM) ile şifreli saklanır, yedeklemeye dahil edilmez
- Ekran görüntüsü engelleme (FLAG_SECURE), koyu tema, Material You

### Dışarıdan şirket ağına erişim

- **Dahili WireGuard VPN**: BT'den alınan `.conf` dosyası içe aktarılır, tünel uygulama içinden açılır.
  Varsayılan olarak yalnızca QuickMerge trafiği tünelden geçer. Kilidi açınca otomatik bağlanma seçeneği vardır.
- **ZTNA / VPN ajanları**: Zscaler, Cloudflare One/WARP, Netskope, Twingate, Tailscale, Microsoft Global Secure Access,
  Prisma Access/GlobalProtect, FortiClient, Cisco Secure Client, OpenVPN, Check Point, Ivanti, F5, SonicWall
  yüklüyse algılanır ve tek dokunuşla açılır. Cihazda aktif VPN/ZTNA durumu üst barda gösterilir.
- **ZTNA erişim kimliği**: Cloudflare Access gibi Zero Trust proxy'leri için servis token başlıkları
  (`CF-Access-Client-Id` / `CF-Access-Client-Secret`) ve cihaz sertifikası ile **mTLS**.
- Şirket kök sertifikası telefona yüklenmişse (kullanıcı CA) güvenilir kabul edilir.

## Giriş

| Sunucu | Gerekenler |
| --- | --- |
| Server / Data Center | Sunucu adresi + HTTP access token (Profil → Manage account → HTTP access tokens) |
| Cloud | Workspace + Atlassian e-posta + API token (Atlassian hesap → Güvenlik → kapsamlı API token) |

## Derleme

Gereksinimler: JDK 17+ ve Android SDK (platform 36).

```bash
./gradlew assembleRelease          # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest        # API, diff ve ekran görüntüsü testleri
```

Her push'ta GitHub Actions APK'yı derleyip `QuickMerge-apk` artifact'ı olarak yükler.
### İmzalama

Release APK, `signing/keystore.properties` dosyasındaki anahtarla imzalanır (bu klasör git'e girmez).
Dosya yoksa debug anahtarına düşülür.

```properties
storeFile=signing/quickmerge-release.jks
storePassword=...
keyAlias=quickmerge
keyPassword=...
```

GitHub Actions'ta imzalı APK için repo secrets: `SIGNING_KEYSTORE_BASE64` (`base64 -w0 quickmerge-release.jks`),
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`.

> Güncellemeler aynı anahtarla imzalanmak zorunda. Anahtarı kaybederseniz uygulamayı kaldırıp yeniden kurmanız gerekir.
