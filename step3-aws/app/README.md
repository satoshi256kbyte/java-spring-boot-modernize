# Step3: AWS 移行後の完成形

## 概要

Step2（Spring Boot 4.1.x + Java 25 LTS）をベースに、
AWS ネイティブアーキテクチャへ移行した完成形です。

- セッション: Redis（ElastiCache）に外部化
- ファイル: S3 に外部化
- DB 認証: Secrets Manager からの動的注入（コード改修不要）
- インフラ: AWS CDK (TypeScript) で IaC 化
- コンテナ: ECS (Fargate) + ALB

## アーキテクチャ

```text
[ユーザー] → [ALB] → [ECS Fargate (Spring Boot 4.1 / Java 25)]
                         ├── [Aurora MySQL]  ← Secrets Manager で認証情報注入
                         ├── [ElastiCache Redis]  ← セッション保存
                         └── [S3]  ← ファイルストレージ
```

## 技術スタック

| 項目 | 技術 |
|------|------|
| フレームワーク | Spring Boot 4.1.x |
| Java | 25（LTS） |
| テンプレート | Thymeleaf |
| DB | Aurora MySQL 8.0（ローカル: MySQL 8.0） |
| セッション | Spring Session + Redis |
| ファイル | S3（ローカル: ローカルディスク） |
| 機密情報 | Secrets Manager → 環境変数注入 |
| IaC | AWS CDK (TypeScript) |
| コンテナ | ECS (Fargate) |
| LB | Application Load Balancer |

## ローカル起動手順

```bash
cd app
docker-compose up --build
open http://localhost:8080
```

ログイン情報: `admin` / `admin123`

ローカルでは `local` プロファイルが有効になり:

- MySQL 8.0 コンテナに直接接続
- Redis コンテナでセッション外部化
- ファイルはローカルディスク（./uploads）に保存

## テスト実行

```bash
cd app
./mvnw verify
./mvnw checkstyle:check
```

## AWS デプロイ手順

```bash
cd infra
npm install
npx cdk bootstrap
npx cdk deploy --all
```

デプロイ後、ALB の DNS 名が出力されます。

## CDK スタック構成

| スタック | リソース |
|----------|----------|
| NetworkStack | VPC, サブネット, SG, VPC BPA 除外 |
| DataStack | Aurora MySQL, ElastiCache Redis, Secrets Manager |
| AppStack | ECS Cluster, Fargate Service, ALB, S3 |

## Step2 からの主要な変更点

### 1. セッション外部化（Redis）

```yaml
# application-aws.yml
spring:
  session:
    store-type: redis
    redis:
      namespace: employee:session
  data:
    redis:
      host: ${REDIS_HOST}
      port: ${REDIS_PORT}
```

### 2. DB 認証情報の動的注入（Secrets Manager）

```yaml
# application-aws.yml - コード改修不要、環境変数で注入
spring:
  datasource:
    url: jdbc:mysql://${DB_HOST}:${DB_PORT}/${DB_NAME}
    username: ${DB_USERNAME}
    password: ${DB_PASSWORD}
```

ECS タスク定義で Secrets Manager から環境変数として注入:

```typescript
// CDK: app-stack.ts
secrets: {
  DB_USERNAME: ecs.Secret.fromSecretsManager(dbSecret, 'username'),
  DB_PASSWORD: ecs.Secret.fromSecretsManager(dbSecret, 'password'),
},
```

### 3. ファイルストレージの S3 外部化

```java
// プロファイルで切り替え
@Service @Profile("aws")   → S3FileStorageService
@Service @Profile("local") → LocalFileStorageService
```

### 4. VPC Block Public Access 対応

```typescript
// CDK: network-stack.ts
new ec2.CfnVPCBlockPublicAccessExclusion(this, 'BpaExclusion', {
  internetGatewayExclusionMode: 'allow-bidirectional',
  vpcId: vpc.vpcId,
});
```

## モダナイズの成果（全ステップの総括）

| 課題 | Step1 | Step2 | Step3 |
|------|-------|-------|-------|
| EOL フレームワーク | ⚠️ Spring Boot 2.7 | ✅ 4.1 | ✅ 4.1 |
| EOL ランタイム | ⚠️ Java 11 | ✅ Java 25 (LTS) | ✅ Java 25 (LTS) |
| EOL DB | ⚠️ MySQL 5.7 | ✅ MySQL 8.0 | ✅ Aurora MySQL |
| スケーラビリティ | ❌ 単一コンテナ | ❌ 単一コンテナ | ✅ Fargate Auto Scaling |
| セッション | ❌ インメモリ | ❌ インメモリ | ✅ Redis 外部化 |
| 機密情報管理 | ❌ ハードコード | ❌ ハードコード | ✅ Secrets Manager |
| ファイル保存 | ❌ ローカル | ❌ ローカル | ✅ S3 |
| IaC | ❌ なし | ❌ なし | ✅ CDK |
