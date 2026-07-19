# Step3: AWS 移行後の完成形

## 概要

`step3-aws/`は、Step2（Spring Boot 4.1.x + Java 25 LTS）のアプリケーションを
AWSネイティブなアーキテクチャへ移行した完成形です。以下の2つのディレクトリで構成されています。

| ディレクトリ | 内容 |
|------|------|
| [`app/`](./app/) | Spring Bootアプリケーション本体（S3・Redis・Secrets Manager対応） |
| [`infra/`](./infra/) | AWS CDK (TypeScript) によるインフラ定義一式 |

各ディレクトリの詳細は、それぞれの`README.md`（[`app/README.md`](./app/README.md)、
[`infra/README.md`](./infra/README.md)）を参照してください。本ファイルは、
両者を組み合わせた**デプロイの全体の流れ**をまとめたものです。

## アーキテクチャ

```text
[ユーザー] → [ALB] → [ECS Fargate (Spring Boot 4.1 / Java 25)]
                         ├── [Aurora MySQL 8.0]   ← Secrets Manager で認証情報注入
                         ├── [ElastiCache Redis]  ← セッション保存
                         └── [S3]                 ← 顔写真ファイルストレージ
```

CDKスタックは3つに分かれており、`infra/bin/infra.ts`で以下の依存順に定義されています。

```text
EmployeeManagement-Network（VPC）
        │
        ▼
EmployeeManagement-Data（Aurora MySQL, ElastiCache Redis, Secrets Manager）
        │
        ▼
EmployeeManagement-App（ECS Fargate, ALB, S3）
```

## 前提条件

- AWSアカウント・AWS CLIの認証設定が済んでいること
- Node.js（CDK実行用）・Dockerがインストール済みであること
- **VPC Block Public Access（BPA）がアカウント全体で`block-bidirectional`になっている環境の場合**、
  `NetworkStack`側で`CfnVPCBlockPublicAccessExclusion`による除外設定を
  既に組み込み済みです（`infra/lib/network-stack.ts`）。ALBのインバウンド・
  NAT経由のアウトバウンドの両方を通すため`allow-bidirectional`を指定しています。
  この除外がないと、ALBやECSタスクのイメージ取得・CloudWatch到達がタイムアウトします。
- **動作確認はMac（Apple Silicon）で執筆・デプロイした場合のみ行っています。**
  `AppStack`の`ecs.ContainerImage.fromAsset('../app')`は`cdk deploy`実行マシン上で
  Dockerイメージをネイティブビルドするため、Fargateタスクの`runtimePlatform`を
  ARM64（Graviton）に合わせています。Aurora・ElastiCacheのインスタンスタイプも
  同様にGraviton系（`db.t4g.medium`/`cache.t4g.micro`）に揃えています。
  x86_64マシン（Intel Mac・多くのCIランナー等）からビルド・デプロイする場合は、
  `runtimePlatform`のアーキテクチャ指定とDB/キャッシュのインスタンスタイプを
  x86_64系に読み替える必要があります。

## デプロイ手順

### 1. インフラの依存パッケージをインストール

```bash
cd infra
npm install
```

### 2. CDK Bootstrap（初回のみ、リージョン・アカウントごとに1回）

```bash
npx cdk bootstrap
```

### 3. デプロイ

```bash
npx cdk deploy --all
```

`AppStack`は`ecs.ContainerImage.fromAsset('../app')`で
`app/`ディレクトリのDockerfileを直接ビルドし、CDKのブートストラップ用ECRリポジトリへ
自動でpushします。**事前に手動でDockerイメージをビルド・pushする必要はありません。**

`--all`を付けることで、Network→Data→Appの依存順にCDKが自動で解決してデプロイします。
特定のスタックだけデプロイしたい場合は、スタック名を直接指定します。

```bash
npx cdk deploy EmployeeManagement-Network
npx cdk deploy EmployeeManagement-Data
npx cdk deploy EmployeeManagement-App
```

### 4. デプロイ結果の確認

デプロイ完了後、`AppStack`の出力（`CfnOutput`）としてALBのDNS名とS3バケット名が
表示されます。

```bash
# 出力内容を確認したい場合
npx cdk deploy --all --outputs-file outputs.json
cat outputs.json
```

表示された`AlbDnsName`にブラウザでアクセスし、`admin` / `admin123`でログインして
CRUD操作・顔写真アップロードが正常に動作することを確認してください。

```bash
open http://<AlbDnsNameの値>
```

### 5. テンプレートの事前確認（デプロイ前に内容を見たい場合）

```bash
cd infra
npx cdk synth
```

## ローカルでの動作確認（デプロイ前の事前確認用）

AWSへデプロイする前に、ローカルでも`local`プロファイルで動作確認できます
（MySQL・Redisはdocker-composeのコンテナ、ファイルストレージはローカルディスクを使用）。

```bash
cd app
docker-compose up --build
open http://localhost:8080
```

詳細は[`app/README.md`](./app/README.md)を参照してください。

## 削除

検証後にリソースを削除する場合は、依存関係の逆順（App→Data→Network）で
自動的に解決されるため、`--all`をそのまま使えます。

```bash
cd infra
npx cdk destroy --all
```

S3バケットは`autoDeleteObjects: true`・`removalPolicy: DESTROY`が設定済みのため、
バケット内にオブジェクトが残っていても削除できます。Aurora MySQLも同様に
検証用途として削除可能な設定になっています。

## トラブルシューティング

| 症状 | 原因・対処 |
|------|------|
| ECSタスクが起動しない／CloudWatch Logsが届かない | VPC BPAの除外設定（`allow-bidirectional`）が正しく適用されているか、`EmployeeManagement-Network`スタックの出力を確認 |
| `cdk deploy`が循環依存エラーになる | 本リポジトリでは`DataStack`と`AppStack`間のセキュリティグループ参照をCIDRベースのIngressルールに変更済み（`infra/lib/data-stack.ts`）。カスタマイズ時にSG同士を直接参照させると再発する可能性あり |
| ログイン後に画面が表示されない | `SPRING_PROFILES_ACTIVE=aws`が正しくECSタスクに渡っているか、Secrets ManagerのDB認証情報が正しく注入されているか確認 |
| `Cannot find version X.XX.X for aurora-mysql`でデプロイが失敗する | AWS側でAurora MySQLのマイナーバージョンが順次廃止されるため発生。`aws rds describe-db-engine-versions --engine aurora-mysql`で現在利用可能なバージョンを確認し、`infra/lib/data-stack.ts`の`AuroraMysqlEngineVersion`を更新する（詳細は[`infra/README.md`](./infra/README.md)） |
| ECSタスクが`exec format error`で起動に失敗し、Circuit Breakerが発動する | コンテナイメージとFargateタスクの`runtimePlatform`のCPUアーキテクチャが不一致。本リポジトリはARM64ホストでのビルドを前提にARM64で統一済み。x86_64マシンでビルドする場合は`app-stack.ts`の`runtimePlatform`をX86_64に変更するか、Docker側にbuildxを導入してイメージをlinux/amd64にクロスビルドする |
| `docker build`が`does not provide the specified platform`で失敗する | `--platform`指定によるクロスアーキテクチャビルドに、buildx（BuildKit）を使わない旧来のlegacy builderで対応できないため発生。`docker buildx version`でbuildxが使えるか確認するか、本リポジトリのようにFargate側のアーキテクチャをビルドマシンのネイティブアーキテクチャに合わせる |

## コード品質（infra/）

`infra/`にはESLint・Prettier・[cdk-nag](https://github.com/cdklabs/cdk-nag)を導入済みです。

```bash
cd infra
npm run lint          # ESLint
npm run format:check  # Prettierフォーマットチェック
npx cdk synth          # cdk-nagのAwsSolutionsChecksも自動実行される
```

デモサンプルとして意図的に許容しているセキュリティ・運用面のトレードオフは、
各CDKスタックファイル末尾の`Validations.of(this).acknowledge(...)`に理由付きで
記録しています。詳細は[`infra/README.md`](./infra/README.md)を参照してください。
