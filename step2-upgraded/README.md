# Step2: Spring Boot 4.1 + Java 25 へアップグレード済みアプリケーション

## 概要

Step1（Spring Boot 2.7 + Java 11）を、AWS Transform custom による
自動変換で Spring Boot 4.1.x + Java 25 LTS にアップグレードした状態です。
機能・画面構成はStep1と同一で、フレームワーク・ランタイムの世代交代のみを
行っています（Redis/S3等のAWSサービス外部化はStep3で対応）。
変換手順の詳細は[`transform-guide/`](../transform-guide/)を参照してください。

## 構成図

```mermaid
flowchart TD
    Browser["ブラウザ / API クライアント"]

    subgraph Server["1台のサーバー（docker-compose）"]
        App["app コンテナ\nSpring Boot 4.1.x / Java 25 LTS\n:8080"]
        DB[("db コンテナ\nMySQL 8.0\n:3306")]
        Volume[("ローカルディスク Volume\n(社員の顔写真)")]
    end

    Browser -- "HTTP :8080" --> App
    App -- "JDBC :3306" --> DB
    App --> Volume
```

## 技術スタック

| 項目 | 技術 |
|------|------|
| フレームワーク | Spring Boot 4.1.x |
| Java | 25（LTS） |
| テンプレート | Thymeleaf |
| DB | MySQL 8.0 |
| ORM | Spring Data JPA (Hibernate) |
| DB マイグレーション | Flyway（`spring-boot-starter-flyway`経由） |
| セキュリティ | Spring Security（`SecurityFilterChain` Bean方式） |
| バッチ | @Scheduled（勤続年数計算） |
| Lint | Checkstyle |
| テスト | JUnit 5, Mockito, Testcontainers, Selenium |

## Step1からの主な変更点

| 項目 | Step1 | Step2 |
|------|-------|-------|
| 名前空間 | `javax.persistence`/`javax.validation`/`javax.servlet` | `jakarta.*` |
| セキュリティ設定 | `WebSecurityConfigurerAdapter` | `SecurityFilterChain` Bean + ラムダDSL |
| セキュリティAPI | `authorizeRequests()`/`antMatchers()` | `authorizeHttpRequests()`/`requestMatchers()` |
| Jackson | Jackson 2（`com.fasterxml.jackson`） | Jackson 3（`tools.jackson`） |
| MySQL Connector | `mysql:mysql-connector-java` | `com.mysql:mysql-connector-j` |
| Thymeleaf Security | `thymeleaf-extras-springsecurity5` | `thymeleaf-extras-springsecurity6` |

自動変換の詳細な検証結果（自動処理できた点・手動修正が必要だった点）は
[`transform-guide/conversion-notes.md`](../transform-guide/conversion-notes.md)にまとめています。

## ビルド設定ファイル

| ファイル | 役割 |
|------|------|
| `pom.xml` | Mavenのプロジェクト設定ファイル。依存ライブラリの宣言、Javaのバージョン、ビルド方法(Checkstyle・テストの実行設定など)をまとめて定義する |
| `checkstyle.xml` | コーディング規約(命名規則・import・空白・ブロックの書き方など)を定義する設定ファイル。Checkstyleが用意している個別のチェック項目(モジュール)を、このプロジェクト用に選んで組み合わせたカスタム設定であり、Google/Sunの既製ルールセットをそのまま使っているわけではない |

`pom.xml`が「何を使ってどうビルドするか」、`checkstyle.xml`が「コードの書き方として何を許可し、何を違反とするか」を決める、という役割分担になっている。

## Dockerfileの説明

このDockerfileは2段階(マルチステージ)ビルドになっている。

```dockerfile
# Stage 1: Build
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
COPY checkstyle.xml .
RUN mvn package -DskipTests -B

# Stage 2: Run
FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

| ステージ | ベースイメージ | 内容 |
|------|------|------|
| Stage 1（Build） | `maven:3.9-eclipse-temurin-25`（Maven + JDK同梱） | `pom.xml`を先にコピーして依存ライブラリだけ先にダウンロード(`dependency:go-offline`)、その後ソースコードをコピーしてビルド(`mvn package`)し、実行可能なJarファイルを作る |
| Stage 2（Run） | `eclipse-temurin:25-jre`（JRE=実行環境のみ、JDKやMavenは含まない） | Stage 1で作られたJarファイルだけをコピーし、`java -jar`で起動する |

2段階に分けている理由は、**最終的なコンテナイメージを軽量にするため**。ビルドに必要なMavenやJDKのフルセットは最終イメージには含めず、実行に最低限必要なJRE(Java実行環境)とJarファイルだけを含んだ小さいイメージにする、という一般的なDockerのベストプラクティス。

`pom.xml`を先にコピーして依存関係だけ先に解決している(`COPY pom.xml .` → `RUN mvn dependency:go-offline`のあとに`COPY src ./src`)のも意図的で、ソースコードだけを変更した再ビルド時に、Dockerのレイヤーキャッシュが効いて依存ライブラリの再ダウンロードをスキップできる。

## 起動手順

```bash
# コンテナをビルドして起動
docker-compose up --build

# ブラウザでアクセス
open http://localhost:8080
```

ログイン情報:

- ユーザー名: `admin`
- パスワード: `admin123`

## 画面一覧

| パス | 説明 |
|------|------|
| /login | ログイン画面 |
| /employees | 社員一覧（部署フィルタ付き） |
| /employees/new | 社員登録 |
| /employees/{id}/edit | 社員編集 |
| /employees/{id}/photo | 社員の顔写真取得 |
| /departments | 部署一覧 |

## REST API

| メソッド | パス | 説明 |
|----------|------|------|
| GET | /api/employees | 社員一覧 |
| GET | /api/employees?departmentId={id} | 部署別社員一覧 |
| GET | /api/employees/{id} | 社員詳細 |
| POST | /api/employees | 社員登録 |
| PUT | /api/employees/{id} | 社員更新 |
| DELETE | /api/employees/{id} | 社員削除 |
| GET | /api/departments | 部署一覧 |

API は Basic 認証が必要です:

```bash
curl -u admin:admin123 http://localhost:8080/api/employees
```

## テスト実行

```bash
# ユニットテスト + 統合テスト
./mvnw verify

# Checkstyle
./mvnw checkstyle:check

# E2E テスト（Selenium + Testcontainers）
./mvnw verify -Pe2e
```

## DB構成

テーブル定義・初期データは手動でMySQLに投入しているのではなく、
`src/main/resources/db/migration/`配下のSQLファイルを**Flyway**が
アプリ起動時に自動で適用する形で管理している。

| ファイル | 内容 |
|------|------|
| `V1__create_tables.sql` | `departments`/`employees`テーブルの`CREATE TABLE`定義 |
| `V2__insert_sample_data.sql` | 部署5件・社員20件程度のサンプルデータの`INSERT` |
| `V3__add_photo_key_to_employees.sql` | 顔写真機能用の`photo_key`カラム追加(`ALTER TABLE`) |
| `V4__change_status_column_to_varchar.sql` | `status`カラムをMySQL固有の`ENUM`型から`VARCHAR(255)`に変更(MySQLバージョン間の移植性向上) |

`V数字__説明`という命名規則のファイルを置いておくと、`application.yml`の
`spring.flyway.locations: classpath:db/migration`設定により、
起動時にまだ適用されていない番号のものだけが順番に自動実行される。
Gitでコード管理された「スキーマの設計図」として扱える点がポイント。

### departments テーブル

| カラム | 型 | 説明 |
|--------|------|------|
| id | BIGINT | 部署ID |
| name | VARCHAR(100) | 部署名 |
| created_at | DATETIME | 作成日時 |
| updated_at | DATETIME | 更新日時 |

### employees テーブル

| カラム | 型 | 説明 |
|--------|------|------|
| id | BIGINT | 社員ID |
| name | VARCHAR(100) | 氏名 |
| email | VARCHAR(255) | メールアドレス |
| department_id | BIGINT | 所属部署（FK） |
| hire_date | DATE | 入社日 |
| years_of_service | INT | 勤続年数 |
| status | ENUM | 在籍状況（ACTIVE/INACTIVE） |
| photo_key | VARCHAR(255) | 顔写真の保存キー（ローカルファイル名、NULL可） |
| created_at | DATETIME | 作成日時 |
| updated_at | DATETIME | 更新日時 |

## Step2の時点でまだ残っている課題（Step3で対応）

- セッションがインメモリのまま（複数インスタンスへのスケールアウト不可）
- 顔写真ファイルがローカルディスク保存のまま（コンテナ再作成で消える）
- DB接続情報が`application.yml`にハードコード
- インフラがdocker-compose止まりで、AWSへのデプロイ手段がない

これらはStep3（[`step3-aws/`](../step3-aws/)）でRedis・S3・Secrets Manager・
ECS Fargateへの移行によって解消しています。
