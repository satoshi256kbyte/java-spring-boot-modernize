import * as cdk from 'aws-cdk-lib';
import { Validations } from 'aws-cdk-lib';
import * as ec2 from 'aws-cdk-lib/aws-ec2';
import * as ecs from 'aws-cdk-lib/aws-ecs';
import * as ecsPatterns from 'aws-cdk-lib/aws-ecs-patterns';
import * as elasticache from 'aws-cdk-lib/aws-elasticache';
import * as logs from 'aws-cdk-lib/aws-logs';
import * as rds from 'aws-cdk-lib/aws-rds';
import * as s3 from 'aws-cdk-lib/aws-s3';
import * as secretsmanager from 'aws-cdk-lib/aws-secretsmanager';
import { Construct } from 'constructs';

export interface AppStackProps extends cdk.StackProps {
  vpc: ec2.Vpc;
  dbSecret: secretsmanager.ISecret;
  redisCluster: elasticache.CfnCacheCluster;
  dbCluster: rds.DatabaseCluster;
  bpaExclusion: ec2.CfnVPCBlockPublicAccessExclusion;
}

export class AppStack extends cdk.Stack {
  constructor(scope: Construct, id: string, props: AppStackProps) {
    super(scope, id, props);

    const { vpc, dbSecret, redisCluster, dbCluster, bpaExclusion } = props;

    // S3 Bucket for file storage
    // バケット名はグローバルに一意である必要があるため、命名規則に加えて
    // アカウントID・リージョンを付与する
    const storageBucket = new s3.Bucket(this, 'StorageBucket', {
      bucketName: `employee-management-s3-photos-${this.account}-${this.region}`,
      encryption: s3.BucketEncryption.S3_MANAGED,
      blockPublicAccess: s3.BlockPublicAccess.BLOCK_ALL,
      removalPolicy: cdk.RemovalPolicy.DESTROY,
      autoDeleteObjects: true,
    });

    // ECS Cluster
    const cluster = new ecs.Cluster(this, 'Cluster', {
      vpc,
      clusterName: 'employee-management-ecs-cluster',
      containerInsightsV2: ecs.ContainerInsights.ENABLED,
    });

    // Fargate タスクのログ出力先
    const webLogGroup = new logs.LogGroup(this, 'WebLogGroup', {
      logGroupName: '/ecs/employee-management-ecs-web',
      retention: logs.RetentionDays.ONE_MONTH,
      removalPolicy: cdk.RemovalPolicy.DESTROY,
    });

    // Fargate Service with ALB
    const fargateService =
      new ecsPatterns.ApplicationLoadBalancedFargateService(
        this,
        'FargateService',
        {
          cluster,
          serviceName: 'employee-management-ecs-web',
          loadBalancerName: 'employee-management-alb-web',
          cpu: 512,
          memoryLimitMiB: 1024,
          desiredCount: 2,
          minHealthyPercent: 100,
          circuitBreaker: { rollback: true },
          // このプロジェクトはARM64(Graviton)で統一する。ecs.ContainerImage.fromAssetは
          // `cdk deploy`実行マシン上でネイティブビルドされるため、buildx(BuildKit)無しでも
          // Apple Silicon等のarm64ホストでそのままビルド・デプロイできる
          runtimePlatform: {
            cpuArchitecture: ecs.CpuArchitecture.ARM64,
            operatingSystemFamily: ecs.OperatingSystemFamily.LINUX,
          },
          taskSubnets: {
            subnetType: ec2.SubnetType.PRIVATE_WITH_EGRESS,
          },
          taskImageOptions: {
            family: 'employee-management-ecs-task-def-web',
            // 実際のデプロイ時は ECR イメージを指定
            image: ecs.ContainerImage.fromAsset('../app'),
            containerPort: 8080,
            environment: {
              SPRING_PROFILES_ACTIVE: 'aws',
              DB_HOST: dbCluster.clusterEndpoint.hostname,
              DB_PORT: dbCluster.clusterEndpoint.port.toString(),
              DB_NAME: 'employee_db',
              REDIS_HOST: redisCluster.attrRedisEndpointAddress,
              REDIS_PORT: redisCluster.attrRedisEndpointPort,
              S3_BUCKET_NAME: storageBucket.bucketName,
              AWS_REGION: this.region,
            },
            secrets: {
              DB_USERNAME: ecs.Secret.fromSecretsManager(dbSecret, 'username'),
              DB_PASSWORD: ecs.Secret.fromSecretsManager(dbSecret, 'password'),
            },
            logDriver: ecs.LogDrivers.awsLogs({
              streamPrefix: 'web',
              logGroup: webLogGroup,
            }),
          },
          healthCheckGracePeriod: cdk.Duration.seconds(120),
        },
      );

    // ALB/ECSタスクはIGW経由の通信(イメージ取得・CloudWatch到達)に依存するため、
    // VPC BPA除外の適用が完了してから起動されるよう依存関係を明示する
    fargateService.node.addDependency(bpaExclusion);

    // ALBのヘルスチェックは"/"にGETするが、Spring Securityで認証必須のため
    // 未認証だと302がかえりデフォルトの200判定に失敗する。認証不要な
    // ヘルスチェック専用パスに向ける
    fargateService.targetGroup.configureHealthCheck({
      path: '/actuator/health',
      healthyHttpCodes: '200',
    });

    // Allow Fargate tasks to access S3
    storageBucket.grantReadWrite(fargateService.taskDefinition.taskRole);

    // Auto-scaling
    const scaling = fargateService.service.autoScaleTaskCount({
      minCapacity: 2,
      maxCapacity: 10,
    });
    scaling.scaleOnCpuUtilization('CpuScaling', {
      targetUtilizationPercent: 70,
    });

    // Outputs
    new cdk.CfnOutput(this, 'AlbDnsName', {
      value: fargateService.loadBalancer.loadBalancerDnsName,
    });
    new cdk.CfnOutput(this, 'S3BucketName', {
      value: storageBucket.bucketName,
    });

    // cdk-nag: ウェビナー用デモサンプルとして意図的に許容しているトレードオフ
    // （本番運用時はそれぞれ有効化・見直しを推奨）
    Validations.of(this).acknowledge(
      {
        id: 'AwsSolutions::AwsSolutions-S1',
        reason: 'デモ用サンプルのため、S3のサーバーアクセスログは未設定です。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-S10',
        reason:
          'デモ用サンプルのため、S3バケットポリシーでのSSL強制は未設定です。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-ELB2',
        reason: 'デモ用サンプルのため、ALBのアクセスログは未設定です。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-EC23',
        reason:
          'ALBは社員が外部からアクセスするパブリック向けエンドポイントのため、' +
          '0.0.0.0/0からのインバウンドを許可しています（想定通りの構成）。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-ECS2',
        reason:
          '環境変数に含めているのは接続先ホスト名・ポート等の非機密情報のみで、' +
          'DB認証情報はsecretsプロパティ経由でSecrets Managerから注入しています。',
      },
      {
        id: 'AwsSolutions-IAM5[Action::s3:GetObject*]',
        reason:
          '顔写真アップロード機能のため、Bucket#grantReadWriteで付与される' +
          'S3の標準的なワイルドカードアクション（対象はStorageBucket内に限定）です。',
      },
      {
        id: 'AwsSolutions-IAM5[Action::s3:GetBucket*]',
        reason:
          '同上（Bucket#grantReadWriteによる標準権限、対象はStorageBucketに限定）。',
      },
      {
        id: 'AwsSolutions-IAM5[Action::s3:List*]',
        reason:
          '同上（Bucket#grantReadWriteによる標準権限、対象はStorageBucketに限定）。',
      },
      {
        id: 'AwsSolutions-IAM5[Action::s3:DeleteObject*]',
        reason:
          '同上（Bucket#grantReadWriteによる標準権限、対象はStorageBucketに限定）。',
      },
      {
        id: 'AwsSolutions-IAM5[Action::s3:Abort*]',
        reason:
          '同上（Bucket#grantReadWriteによる標準権限、対象はStorageBucketに限定）。',
      },
      {
        id: 'AwsSolutions-IAM5[Resource::<StorageBucket19DB2FF8.Arn>/*]',
        reason:
          '顔写真オブジェクト用のキー(employee-photos/*)はバケット内で動的に生成されるため、' +
          'バケット配下のオブジェクト全体(.../*)への権限としています。',
      },
      {
        id: 'AwsSolutions-IAM5[Resource::*]',
        reason:
          'ECSタスク実行ロールにCDKが自動付与する、ECRイメージ取得・CloudWatch Logs出力用の' +
          '標準的なワイルドカード権限です。',
      },
    );
  }
}
