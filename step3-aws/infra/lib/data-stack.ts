import * as cdk from 'aws-cdk-lib';
import { Validations } from 'aws-cdk-lib';
import * as ec2 from 'aws-cdk-lib/aws-ec2';
import * as rds from 'aws-cdk-lib/aws-rds';
import * as elasticache from 'aws-cdk-lib/aws-elasticache';
import * as secretsmanager from 'aws-cdk-lib/aws-secretsmanager';
import { Construct } from 'constructs';

export interface DataStackProps extends cdk.StackProps {
  vpc: ec2.Vpc;
}

export class DataStack extends cdk.Stack {
  public readonly dbCluster: rds.DatabaseCluster;
  public readonly dbSecret: secretsmanager.ISecret;
  public readonly redisCluster: elasticache.CfnCacheCluster;

  constructor(scope: Construct, id: string, props: DataStackProps) {
    super(scope, id, props);

    const { vpc } = props;

    // Fargate タスクが乗るプライベートサブネットの CIDR
    // Data/App スタック間で SecurityGroup オブジェクトを直接共有すると
    // 循環依存になるため、CIDR ベースで許可する
    const appSubnetCidrs = vpc
      .selectSubnets({
        subnetType: ec2.SubnetType.PRIVATE_WITH_EGRESS,
      })
      .subnets.map((subnet) => subnet.ipv4CidrBlock);

    // Security Group for Aurora
    const dbSg = new ec2.SecurityGroup(this, 'DbSg', {
      vpc,
      securityGroupName: 'employee-management-sg-aurora',
      description: 'Security group for Aurora MySQL',
      allowAllOutbound: false,
    });
    appSubnetCidrs.forEach((cidr, index) => {
      dbSg.addIngressRule(
        ec2.Peer.ipv4(cidr),
        ec2.Port.tcp(3306),
        `Allow from Fargate app subnet ${index}`,
      );
    });

    // Aurora MySQL Cluster
    this.dbCluster = new rds.DatabaseCluster(this, 'AuroraCluster', {
      clusterIdentifier: 'employee-management-rds-employee-db',
      credentials: rds.Credentials.fromGeneratedSecret('admin', {
        secretName: 'employee-management-secretsmanager-db-credentials',
      }),
      // Aurora MySQLのマイナーバージョンはAWS側で順次廃止されるため、
      // デプロイが「Cannot find version」で失敗する場合は
      // `aws rds describe-db-engine-versions --engine aurora-mysql`で
      // 現在利用可能なバージョンを確認し、ここを更新すること
      engine: rds.DatabaseClusterEngine.auroraMysql({
        version: rds.AuroraMysqlEngineVersion.VER_3_12_0,
      }),
      writer: rds.ClusterInstance.provisioned('Writer', {
        // ECS Fargate側をARM64(Graviton)に統一しているため、DB/キャッシュも
        // Graviton系(T4G)で揃える
        instanceType: ec2.InstanceType.of(
          ec2.InstanceClass.T4G,
          ec2.InstanceSize.MEDIUM,
        ),
      }),
      vpc,
      vpcSubnets: { subnetType: ec2.SubnetType.PRIVATE_ISOLATED },
      securityGroups: [dbSg],
      defaultDatabaseName: 'employee_db',
      storageEncrypted: true,
      removalPolicy: cdk.RemovalPolicy.DESTROY,
    });

    // Secrets Manager から DB 認証情報を参照
    this.dbSecret = this.dbCluster.secret!;

    // Security Group for Redis
    const redisSg = new ec2.SecurityGroup(this, 'RedisSg', {
      vpc,
      securityGroupName: 'employee-management-sg-redis',
      description: 'Security group for ElastiCache Redis',
      allowAllOutbound: false,
    });
    appSubnetCidrs.forEach((cidr, index) => {
      redisSg.addIngressRule(
        ec2.Peer.ipv4(cidr),
        ec2.Port.tcp(6379),
        `Allow from Fargate app subnet ${index}`,
      );
    });

    // ElastiCache Redis subnet group
    const redisSubnetGroup = new elasticache.CfnSubnetGroup(
      this,
      'RedisSubnetGroup',
      {
        cacheSubnetGroupName: 'employee-management-elasticache-subnet-group',
        description: 'Subnet group for Redis',
        subnetIds: vpc.selectSubnets({
          subnetType: ec2.SubnetType.PRIVATE_ISOLATED,
        }).subnetIds,
      },
    );

    // ElastiCache Redis cluster
    this.redisCluster = new elasticache.CfnCacheCluster(this, 'RedisCluster', {
      clusterName: 'employee-management-elasticache-session',
      cacheNodeType: 'cache.t4g.micro',
      engine: 'redis',
      numCacheNodes: 1,
      vpcSecurityGroupIds: [redisSg.securityGroupId],
      cacheSubnetGroupName: redisSubnetGroup.ref,
    });

    // Outputs
    new cdk.CfnOutput(this, 'DbSecretArn', {
      value: this.dbSecret.secretArn,
    });
    new cdk.CfnOutput(this, 'RedisEndpoint', {
      value: this.redisCluster.attrRedisEndpointAddress,
    });

    // cdk-nag: ウェビナー用デモサンプルとして意図的に許容しているトレードオフ
    // （本番運用時はそれぞれ有効化・見直しを推奨）
    Validations.of(this).acknowledge(
      {
        id: 'AwsSolutions::AwsSolutions-SMG4',
        reason:
          'デモ用サンプルのため、Secrets Managerの自動ローテーションは未設定です。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-RDS6',
        reason:
          'IAMデータベース認証は、新規接続数の上限やDBインスタンスへの追加メモリ要件、' +
          'コード改修が発生する点を検討した上で見送り、Secrets Managerによる' +
          'パスワード動的注入を採用しています（design.md参照）。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-RDS10',
        reason:
          'デモ環境として検証後すぐ削除できるよう、Deletion Protectionを無効化し' +
          'removalPolicy: DESTROYと合わせています。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-RDS11',
        reason:
          'デモ用サンプルのため、デフォルトポート(3306)を使用しています。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-RDS14',
        reason: 'デモ用サンプルのため、Backtrackは使用していません。',
      },
      {
        id: 'AwsSolutions::AwsSolutions-AEC5',
        reason:
          'デモ用サンプルのため、Redisのデフォルトポート(6379)を使用しています。',
      },
    );
  }
}
