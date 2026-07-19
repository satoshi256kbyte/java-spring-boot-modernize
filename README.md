# Java Spring Boot モダナイズサンプル

Spring Boot / Java の EOL（サポート終了）フレームワークで稼働するレガシーな
社員管理システムを、AWS Transform custom によるバージョンアップグレードと
AWSネイティブアーキテクチャへの移行によって段階的にモダナイズする様子を
示すサンプルコード集です。

同一の業務アプリケーション（社員・部署のCRUD、顔写真アップロード、勤続年数の
バッチ計算など）を3つの段階（Step1〜Step3）で用意し、各段階での技術スタック・
アーキテクチャの違いを比較できるようにしています。

## ディレクトリ構成

| ディレクトリ | 内容 |
|------|------|
| [`step1-legacy/`](./step1-legacy/) | オンプレミス想定のレガシーアプリ（Spring Boot 2.7 + Java 11 + MySQL 5.7、Dockerコンテナ化のみ） |
| [`step2-upgraded/`](./step2-upgraded/) | Step1をAWS Transform customで自動アップグレードした状態（Spring Boot 4.1 + Java 25 LTS） |
| [`step3-aws/`](./step3-aws/) | Step2をAWSネイティブアーキテクチャへ移行した完成形（ECS Fargate + Aurora + ElastiCache + S3、CDKによるIaC） |
| [`transform-guide/`](./transform-guide/) | AWS Transform custom（`atx`）でStep1→Step2の変換を実行した手順と、実行結果の検証記録 |

各ディレクトリの詳細は、それぞれの`README.md`を参照してください。

## モダナイズの流れ

```mermaid
flowchart LR
    Step1["Step1: レガシー\nSpring Boot 2.7 / Java 11\nMySQL 5.7"]
    Step2["Step2: アップグレード済み\nSpring Boot 4.1 / Java 25 LTS\nMySQL 8.0"]
    Step3["Step3: AWSネイティブ\nECS Fargate + Aurora\n+ ElastiCache + S3"]

    Step1 -- "AWS Transform custom\n(atx)による自動変換" --> Step2
    Step2 -- "AWS CDKによる\nインフラ移行" --> Step3
```

| 項目 | Step1（レガシー） | Step2（アップグレード済み） | Step3（AWS移行後） |
|------|------|------|------|
| フレームワーク | Spring Boot 2.7.18 | Spring Boot 4.1.x | Spring Boot 4.1.x |
| Java | 11 | 25（LTS） | 25（LTS） |
| DB | MySQL 5.7（コンテナ） | MySQL 8.0（コンテナ） | Aurora MySQL 8.0 |
| セッション | インメモリ | インメモリ | ElastiCache Redis |
| ファイル保存 | ローカルディスク | ローカルディスク | S3 |
| 機密情報管理 | ハードコード | ハードコード | Secrets Manager |
| セキュリティ設定 | `WebSecurityConfigurerAdapter` | `SecurityFilterChain` Bean | `SecurityFilterChain` Bean |
| インフラ | docker-compose | docker-compose | AWS CDK（ECS Fargate + ALB） |

Step1→Step2の変換は[`transform-guide/`](./transform-guide/)にまとめた通り、
AWS Transform customのマネージド変換（`AWS/spring-boot-version-upgrade`）で
自動化しています。変換だけでは対応しきれなかった部分（依存関係の細部など）と、
その補い方も同ドキュメントに記録しています。

## クイックスタート

それぞれ単独でローカル起動できます。

```bash
# Step1: レガシーアプリ
cd step1-legacy && docker-compose up --build

# Step2: アップグレード済みアプリ
cd step2-upgraded && docker-compose up --build

# Step3: AWS移行後の完成形（ローカルではlocalプロファイルで動作確認）
cd step3-aws/app && docker-compose up --build
```

いずれも起動後 <http://localhost:8080> にアクセスし、`admin` / `admin123`で
ログインできます（この認証情報はデモ用のハードコード値であり、実運用では
使用しないでください）。

Step3をAWSへ実際にデプロイする手順は[`step3-aws/README.md`](./step3-aws/README.md)
を参照してください。

## 補足

- Step3のAWS CDKコードには[cdk-nag](https://github.com/cdklabs/cdk-nag)を導入し、
  セキュリティ・運用面のベストプラクティスチェックを行っています。デモサンプルとして
  意図的に許容しているトレードオフ（アクセスログ未設定など）は、各スタックファイル末尾に
  理由付きで記録されています。詳細は[`step3-aws/infra/README.md`](./step3-aws/infra/README.md)
  を参照してください。
- このアカウント環境ではVPC Block Public Access（BPA）が有効なため、
  `step3-aws/infra`のNetworkStackで除外設定（`CfnVPCBlockPublicAccessExclusion`）
  を組み込み済みです。
