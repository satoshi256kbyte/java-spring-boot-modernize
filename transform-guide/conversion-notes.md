# AWS Transform custom 変換のポイントと対応しきれなかったもの

## 概要

AWS Transform custom は、Step1（Spring Boot 2.7 + Java 11）を Step2
（Spring Boot 4.1.x + Java 25 LTS）へ、2.7 → 4.1 を一度の変換で
自動アップグレードするための AWS のツールです。
本ドキュメントは、実際にこのリポジトリのコードで確認した「自動変換される内容」と、
「自動化の範囲を超えて手動対応が必要だった内容」を整理したものです。

手順そのものは `transform-guide/README.md` にまとめてあります。
本ドキュメントはその中の Before/After コード例と、実際に手を動かして
初めて判明した「対応しきれなかったもの」の詳細版です。

## Before/After コード例

### 例1: javax → jakarta 名前空間移行（`entity/Employee.java`）

**Before（Step1: Spring Boot 2.7）**

```java
package com.example.employee.entity;

import javax.persistence.Column;
import javax.persistence.Entity;
import javax.persistence.EnumType;
import javax.persistence.Enumerated;
import javax.persistence.FetchType;
import javax.persistence.GeneratedValue;
import javax.persistence.GenerationType;
import javax.persistence.Id;
import javax.persistence.JoinColumn;
import javax.persistence.ManyToOne;
import javax.persistence.Table;
```

**After（Step2: Spring Boot 4.1.x + Java 25 LTS）**

```java
package com.example.employee.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
```

`javax.persistence.*` から `jakarta.persistence.*` への単純なパッケージ名の置換で、
アノテーションの使い方自体は変わらない。

### 例2: WebSecurityConfigurerAdapter → SecurityFilterChain Bean（`config/SecurityConfig.java`）

**Before（Step1）**

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig extends WebSecurityConfigurerAdapter {

    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http
            .authorizeRequests()
                .antMatchers("/css/**", "/js/**").permitAll()
                .anyRequest().authenticated()
            .and()
            .formLogin()
                .loginPage("/login")
                .defaultSuccessUrl("/employees", true)
                .permitAll()
            .and()
            .httpBasic()
            .and()
            .logout()
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            .and()
            .csrf()
                .ignoringAntMatchers("/api/**");
    }

    @Override
    protected void configure(AuthenticationManagerBuilder auth) throws Exception {
        PasswordEncoder encoder = PasswordEncoderFactories
                .createDelegatingPasswordEncoder();
        auth.inMemoryAuthentication()
                .withUser("admin")
                .password(encoder.encode("admin123"))
                .roles("ADMIN");
    }
}
```

**After（Step2、実際に`step2-upgraded/src/main/java/.../config/SecurityConfig.java`に存在するコード）**

```java
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .authorizeHttpRequests(authorize -> authorize
                .requestMatchers("/css/**", "/js/**").permitAll()
                .anyRequest().authenticated()
            )
            .formLogin(form -> form
                .loginPage("/login")
                .defaultSuccessUrl("/employees", true)
                .permitAll()
            )
            .httpBasic(httpBasic -> { })
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            )
            .csrf(csrf -> csrf
                .ignoringRequestMatchers("/api/**")
            );
        return http.build();
    }

    @Bean
    public UserDetailsService userDetailsService() {
        PasswordEncoder encoder = PasswordEncoderFactories
                .createDelegatingPasswordEncoder();
        var user = User.withUsername("admin")
                .password(encoder.encode("admin123"))
                .roles("ADMIN")
                .build();
        return new InMemoryUserDetailsManager(user);
    }
}
```

変更点は3つ。

| 変更点 | Before | After |
|------|--------|-------|
| クラス継承 | `extends WebSecurityConfigurerAdapter` | 継承なし、`SecurityFilterChain` を返す `@Bean` メソッド |
| メソッドチェーン | `.authorizeRequests().antMatchers(...)` | `.authorizeHttpRequests(authorize -> authorize.requestMatchers(...))` |
| 認証ユーザー定義 | `AuthenticationManagerBuilder` を override | `UserDetailsService` を返す `@Bean` メソッド |

### 例3: ファイルストレージのS3化（社員の顔写真アップロード機能）

これは Transform Custom による自動変換ではなく、P.22「ファイルストレージのS3化」の
実演として今回新規実装したものである。Step1/Step2（旧）ではローカルディスクへの直書きだったのに対し、
Step3（新）では既存の未使用スキャフォールド（`FileStorageService` インターフェース）を配線し、
サービス層は S3 の存在を意識しない設計にした。

**旧（Step1/Step2）: `service/PhotoStorageService.java` — ローカルディスクに直書き**

```java
@Service
public class PhotoStorageService {

    private final String uploadDir;

    public PhotoStorageService(@Value("${app.upload.dir}") String uploadDir) {
        this.uploadDir = uploadDir;
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("アップロードされた写真が空です");
        }
        if (!ALLOWED_CONTENT_TYPES.contains(file.getContentType())) {
            throw new IllegalArgumentException(
                    "対応していないファイル形式です（jpg/png/webpのみ）: " + file.getContentType());
        }

        try {
            Path dir = Paths.get(uploadDir);
            Files.createDirectories(dir);

            String extension = extractExtension(file.getOriginalFilename());
            String photoKey = UUID.randomUUID() + extension;
            Path target = dir.resolve(photoKey);

            file.transferTo(target);
            return photoKey;
        } catch (IOException e) {
            throw new RuntimeException("写真の保存に失敗しました", e);
        }
    }

    public InputStream load(String photoKey) {
        try {
            Path target = Paths.get(uploadDir).resolve(photoKey);
            return Files.newInputStream(target);
        } catch (IOException e) {
            throw new RuntimeException("写真の読み込みに失敗しました: " + photoKey, e);
        }
    }
}
```

保存先のパス組み立て・`Files.createDirectories`・`file.transferTo` といった
ファイルI/Oの詳細が、そのままサービスクラスの中に書かれている。

**新（Step3）: `service/EmployeePhotoService.java` — `FileStorageService` に委譲するだけ**

```java
@Service
public class EmployeePhotoService {

    private final FileStorageService fileStorageService;

    public EmployeePhotoService(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    public String store(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("アップロードされた写真が空です");
        }
        if (!ALLOWED_CONTENT_TYPES.contains(file.getContentType())) {
            throw new IllegalArgumentException(
                    "対応していないファイル形式です（jpg/png/webpのみ）: " + file.getContentType());
        }

        String key = "employee-photos/" + UUID.randomUUID() + extractExtension(file.getOriginalFilename());
        try {
            fileStorageService.store(key, file.getInputStream(), file.getContentType(), file.getSize());
        } catch (IOException e) {
            throw new UncheckedIOException("写真の保存に失敗しました", e);
        }
        return key;
    }

    public InputStream load(String photoKey) {
        return fileStorageService.load(photoKey);
    }
}
```

`EmployeePhotoService` 自体はローカルディスクなのかS3なのかを一切知らない。
`FileStorageService` はライブラリではなく、このプロジェクト自身が定義した自前のインターフェースであり、
実装は次の2クラスがこのプロジェクト内に存在する。

```java
// storage/FileStorageService.java（自前定義のインターフェース）
public interface FileStorageService {
    void store(String key, InputStream inputStream, String contentType, long size);
    InputStream load(String key);
    void delete(String key);
    boolean exists(String key);
}
```

実際にS3へアクセスしているのは、この `FileStorageService` の実装クラスである
`S3FileStorageService`（`@Profile("aws")`）である。

```java
// storage/S3FileStorageService.java（実際にS3へアクセスする実装）
@Service
@Profile("aws")
public class S3FileStorageService implements FileStorageService {

    private final S3Client s3Client;
    private final String bucketName;

    public S3FileStorageService(S3Client s3Client, StorageProperties storageProperties) {
        this.s3Client = s3Client;
        this.bucketName = storageProperties.getS3Bucket();
    }

    @Override
    public void store(String key, InputStream inputStream, String contentType, long size) {
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .contentType(contentType)
                .build();
        s3Client.putObject(request, RequestBody.fromInputStream(inputStream, size));
    }

    @Override
    public InputStream load(String key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(key)
                .build();
        return s3Client.getObject(request);
    }
}
```

ローカル開発時は、同じインターフェースを実装した `LocalFileStorageService`（`@Profile("local")`）に
Springが自動的に差し替える。`EmployeePhotoService` のコード自体は一切変更不要で、
起動時に有効な `@Profile` に応じてどちらの実装が注入されるかが決まる。

```text
EmployeePhotoService
        │  (FileStorageService インターフェース経由で呼び出す)
        ▼
  ┌─────────────┴─────────────┐
  │                           │
@Profile("local")       @Profile("aws")
LocalFileStorageService  S3FileStorageService
  │                           │
ローカルディスク            Amazon S3 (S3Client)
```

| 観点 | 旧（Step1/Step2） | 新（Step3） |
|------|------|------|
| 保存先 | ローカルディスク（`Files.transferTo`） | Amazon S3（`S3Client.putObject`、`FileStorageService` 経由） |
| 抽象化 | なし（具象クラス1つのみ） | `FileStorageService` インターフェースで抽象化 |
| 環境切り替え | 不可（コード直書き） | `@Profile("local")` / `@Profile("aws")` で自動切り替え |
| サービス層の責務 | ファイルI/Oの詳細まで自分で書く | キー生成とバリデーションのみ、保存処理は委譲 |

## 対応しきれなかったもの

このセクションは当初、筆者が手動でStep1→Step2を移行した際に苦労した点を
そのままリストにしていたが、実際に`atx custom def exec`を3回実行して
検証した結果、そのほとんどは「Transform Custom自体の限界」ではなかったことが
分かったため、実態に合わせて書き直している。詳細な経緯は
[`README.md`](./README.md)の「変換の実行」セクションを参照。

### 実際にはTransform Customが自動処理できていたもの

以下は手動移行時には筆者が気づかず苦労した点だが、Transform Customは
3回の実行すべてで、追加の指示なしに正しく処理していた。

| 項目 | 内容 |
|------|------|
| テスト用オートコンフィグの分割 | `@AutoConfigureMockMvc`・`@DataJpaTest`・`@AutoConfigureTestDatabase` の新パッケージへの移動・import修正を自動で実施 |
| Jackson 2 → 3 移行 | `ObjectMapper`の import を `com.fasterxml.jackson.databind` から `tools.jackson.databind` へ自動で変更。`@JsonIgnore` 等のアノテーションは `com.fasterxml.jackson.annotation` のまま据え置くという非対称な移行だが、これも正しく処理されていた |
| Testcontainers のメジャーバージョン差 | `mysql`/`junit-jupiter`/`selenium`を旧来の個別アーティファクト名で追加するのではなく、`testcontainers-mysql`等の新しい統一アーティファクト名を使うことで、バージョン不整合の問題自体を回避していた |
| Checkstyle ルール強化 | `ConstantName`ルール厳格化に伴う小文字ロガー変数名（`private static final Logger logger`→`LOGGER`）のリネームを自動で実施 |

### additionalPlanContextへの明記が必要だったもの

以下は1回目・2回目の実行では自動処理されず、実際にビルド・テストを回して
初めて発覚した問題。`config.yaml`の`additionalPlanContext`に修正指示を
明記し、`validationCommands`で検証させたところ、3回目の実行で解消された。
「Transform Customでは対応不可能」ではなく「指示しないと気づかれない」
という性質のものだった。

| 項目 | 内容 |
|------|------|
| Flyway のスターター化 | `flyway-core` を直接依存させるだけでは動かず、`spring-boot-starter-flyway` 経由に切り替える必要があった（切り替えないと Flyway 自体が起動せず、テーブルが1つも作成されない） |
| Dockerfileのベースイメージ | `pom.xml`の`java.version`更新に対して`Dockerfile`のベースイメージがJava 11のまま放置されており、コンテナビルドが失敗する |
| 未使用importの残留 | 修正を試みた形跡（`CookieCsrfTokenRepository`のimport）だけが残り、実装には使われずCheckstyleが失敗する |

### 3回試行後も手動修正が必要だったもの

`additionalPlanContext`で明示的に指示した項目が解消された後も、
以下の細部は自動では直らず、手動で修正した。

| 項目 | 内容 |
|------|------|
| pom.xmlのdescription | 「Legacy (Spring Boot 2.7 + Java 11)」のまま巻き戻っており、実際の中身（4.1/25）と矛盾していた |
| maven-checkstyle-pluginのバージョン | 3.3.1のままで、`includeTestSourceRoots`パラメータが認識されない警告が出ていた |
| README.md | Step1のREADMEがそのままコピーされており、Step2向けの内容に書き換わっていなかった |

これらの多くは「javax → jakarta」のような単純なパターン置換とは性質が異なり、
依存関係の解決やエコシステム側の足並みの乱れ、あるいは「指示の具体性」に
起因するもので、実際にビルド・テストを回してみないと事前には分からない
タイプの問題だった。「メジャーバージョンをまたぐ移行は、ビルド・テストによる
検証と、見つかった問題の`additionalPlanContext`への追記を繰り返すプロセスが
必要になる」という主張の具体例として使える。

## CI/CD への組み込み

AWS Transform custom の CLI（`atx`）は非対話モード（`-x`/`--non-interactive`、
`-t`/`--trust-all-tools`）を持っており、GitHub Actions 等の CI/CD パイプラインに
組み込んで定期実行できる。ポイントは、デプロイ用パイプラインとは別の時間軸で動くことである。
Transform Custom は変換結果を PR として提案するところまでを担当し、
検証・マージ・デプロイは既存のパイプラインにそのまま乗せる。

```mermaid
flowchart LR
    subgraph DeployFlow["デプロイパイプライン（イベント駆動・高頻度）"]
        direction LR
        Push["push / PR"] --> Build["ビルド・テスト"] --> Deploy["デプロイ"]
    end

    subgraph TransformFlow["Transform Customパイプライン（定期実行・低頻度）"]
        direction LR
        Schedule["スケジュール実行\n(例: 月次 cron)"] --> Atx["atx custom def exec\n-x -t（非対話モード）"] --> PR["変換結果をPRとして作成"]
    end

    PR -->|"通常のPRとして合流"| Push
```

```bash
# リポジトリのルートディレクトリで実行する（config.yaml内の相対パス解決のため）
atx custom def exec --configuration file://transform-guide/config.yaml -x -t
```

変換定義名（`transformationName: AWS/spring-boot-version-upgrade`）や
対象リポジトリ・ビルド／検証コマンドは、コマンドラインのフラグではなく
リポジトリにコミット済みの [`config.yaml`](./config.yaml) にまとめてある
（詳細は [`README.md`](./README.md) の「変換の実行」セクションを参照）。

つまり、Transform Custom が直接デプロイまで行うわけではなく、
「アップグレード変更を提案する」部分だけを自動化し、
「検証してデプロイする」部分は既存のデプロイパイプラインをそのまま流用する、という分離になる。

## 参考

- `transform-guide/README.md`: Transform Custom 適用手順の実行コマンド、変換結果の確認方法
- `.kiro/specs/1-webiner-sample-code/tasks.md`: Task 22（Spring Boot 4.1 + Java 25 LTS への移行）
