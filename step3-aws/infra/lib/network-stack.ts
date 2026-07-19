import * as cdk from 'aws-cdk-lib';
import { Validations } from 'aws-cdk-lib';
import * as ec2 from 'aws-cdk-lib/aws-ec2';
import { Construct } from 'constructs';

export class NetworkStack extends cdk.Stack {
  public readonly vpc: ec2.Vpc;
  public readonly bpaExclusion: ec2.CfnVPCBlockPublicAccessExclusion;

  constructor(scope: Construct, id: string, props?: cdk.StackProps) {
    super(scope, id, props);

    this.vpc = new ec2.Vpc(this, 'Vpc', {
      vpcName: 'employee-management-vpc-main',
      maxAzs: 2,
      natGateways: 2,
      subnetConfiguration: [
        {
          cidrMask: 24,
          name: 'Public',
          subnetType: ec2.SubnetType.PUBLIC,
        },
        {
          cidrMask: 24,
          name: 'Private',
          subnetType: ec2.SubnetType.PRIVATE_WITH_EGRESS,
        },
        {
          cidrMask: 24,
          name: 'Isolated',
          subnetType: ec2.SubnetType.PRIVATE_ISOLATED,
        },
      ],
    });

    // VPC Block Public Access の除外設定
    // このアカウントでは BPA が block-bidirectional で有効なため必須
    this.bpaExclusion = new ec2.CfnVPCBlockPublicAccessExclusion(
      this,
      'BpaExclusion',
      {
        internetGatewayExclusionMode: 'allow-bidirectional',
        vpcId: this.vpc.vpcId,
      },
    );

    // VPC の出力
    new cdk.CfnOutput(this, 'VpcId', {
      value: this.vpc.vpcId,
    });

    // cdk-nag: デモ用サンプルのためVPC Flow Logsは未設定(本番運用では有効化推奨)
    Validations.of(this).acknowledge({
      id: 'AwsSolutions::AwsSolutions-VPC7',
      reason:
        'ウェビナー用デモサンプルのため、VPC Flow Logsは有効化していません。本番運用時は有効化を推奨します。',
    });
  }
}
