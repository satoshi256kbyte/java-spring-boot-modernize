#!/usr/bin/env node
import 'source-map-support/register';
import * as cdk from 'aws-cdk-lib';
import { Validations } from 'aws-cdk-lib';
import { AwsSolutionsChecks } from 'cdk-nag';
import { NetworkStack } from '../lib/network-stack';
import { DataStack } from '../lib/data-stack';
import { AppStack } from '../lib/app-stack';

const app = new cdk.App();

if (process.env.CDK_NAG_ENABLED !== 'false') {
  Validations.of(app).addPlugins(
    new AwsSolutionsChecks(app, { verbose: true }),
  );
}

const env = {
  account: process.env.CDK_DEFAULT_ACCOUNT,
  region: process.env.CDK_DEFAULT_REGION || 'ap-northeast-1',
};

const networkStack = new NetworkStack(app, 'EmployeeManagement-Network', {
  env,
});
const dataStack = new DataStack(app, 'EmployeeManagement-Data', {
  env,
  vpc: networkStack.vpc,
});
new AppStack(app, 'EmployeeManagement-App', {
  env,
  vpc: networkStack.vpc,
  dbSecret: dataStack.dbSecret,
  redisCluster: dataStack.redisCluster,
  dbCluster: dataStack.dbCluster,
  bpaExclusion: networkStack.bpaExclusion,
});
