# インフラストラクチャ（AWS CDK）

## 概要

社員管理システムの AWS インフラを AWS CDK (TypeScript) で定義しています。

## スタック構成

### NetworkStack

- VPC（2 AZ）
- パブリック / プライベート / Isolated サブネット
- NAT Gateway
- VPC Block Public Access 除外設定（`allow-bidirectional`）

### DataStack

- Aurora MySQL 8.0（Isolated サブネット、暗号化有効）
- ElastiCache Redis（Isolated サブネット）
- Secrets Manager（Aurora が自動生成する認証情報）

### AppStack

- ECS Cluster + Fargate Service（プライベートサブネット）
- Application Load Balancer（パブリックサブネット）
- S3 バケット（ファイルストレージ、暗号化有効）
- Auto Scaling（CPU 70% でスケールアウト、2〜10 タスク）

## セットアップ

```bash
npm install
```

## デプロイ

```bash
# 初回のみ
npx cdk bootstrap

# 全スタックデプロイ
npx cdk deploy --all

# 特定スタックのみ
npx cdk deploy EmployeeManagement-Network
```

## テンプレート確認

```bash
npx cdk synth
```

## 削除

```bash
npx cdk destroy --all
```

## Lint・フォーマット・cdk-nag

```bash
# ESLint（静的解析）
npm run lint
npm run lint:fix

# Prettier（コードフォーマット）
npm run format
npm run format:check
```

`cdk synth`・`cdk deploy`実行時には[cdk-nag](https://github.com/cdklabs/cdk-nag)の
`AwsSolutionsChecks`が自動で走り、セキュリティ・運用面のベストプラクティスからの
逸脱がないかチェックします（`bin/infra.ts`で有効化）。

このリポジトリはウェビナー用デモサンプルのため、意図的に許容しているトレードオフ
（Deletion Protection無効化、S3/ALBのアクセスログ未設定、デフォルトポート使用など）を
各スタックの末尾で`Validations.of(this).acknowledge(...)`により理由付きで確認済みとして
記録しています。本番環境で流用する場合は、各スタックファイル末尾の`acknowledge`呼び出しを
見直し、必要な項目は実装で対応することを推奨します。

cdk-nagのチェックを一時的に無効にしたい場合（デバッグ時など）は環境変数で切り替えられます。

```bash
CDK_NAG_ENABLED=false npx cdk synth
```

## バージョンについて

`aws-cdk`（CLI）・`aws-cdk-lib`・`constructs`・Node.js関連の依存は、
このサンプル作成時点でのそれぞれの最新版を使用しています。
`npm outdated`で更新の有無を確認できます。

## Aurora MySQLのバージョンについて

`lib/data-stack.ts`の`AuroraMysqlEngineVersion`は特定のマイナーバージョンを
ピン留めしていますが、AWS側でマイナーバージョンは順次廃止されるため、
デプロイ時に以下のようなエラーになることがあります。

```text
Cannot find version X.X.mysql_aurora.X.XX.X for aurora-mysql
```

その場合は、以下のコマンドで現在利用可能なバージョンを確認し、
`lib/data-stack.ts`の該当箇所を更新してください。

```bash
aws rds describe-db-engine-versions --engine aurora-mysql --query "DBEngineVersions[].EngineVersion"
```

## VPC Block Public Access について

このアカウントでは VPC BPA が `block-bidirectional` で有効です。
NetworkStack で除外設定を入れているため、ALB 経由のインバウンド通信と
NAT 経由のアウトバウンド通信が可能です。ECSタスクはこの除外設定の適用完了後に
起動されるよう、`AppStack`側で明示的な依存関係（`addDependency`）を追加しています。
