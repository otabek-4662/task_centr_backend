import {verifyArchive} from './verify-assets.mjs';
import { createHash } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { spawnSync } from 'node:child_process';
import { join } from 'node:path';
const [apk, sourceZip, tools, backendContractSha, androidSha] = process.argv.slice(2);
if (!apk || !sourceZip || !tools || ![backendContractSha,androidSha].every(value=>/^[0-9a-f]{40}$/.test(value||''))) {
  throw Error('Usage: APK SOURCE_ZIP ANDROID_BUILD_TOOLS_DIR BACKEND_CONTRACT_SHA ANDROID_SOURCE_SHA');
}
function execute(command, args) {
  const output=spawnSync(command,args,{encoding:'utf8',maxBuffer:8*1024*1024});
  if (output.status!==0 || output.error) throw Error('Verification failed: '+command);
  return output.stdout;
}
const sha=path=>createHash('sha256').update(readFileSync(path)).digest('hex');
const signer='24cb48cde1319c401a1365b40076649edb9d76534c226390f3601e6991ef8940';
const certs=execute(join(tools,'apksigner'),['verify','--verbose','--print-certs',apk]);
const fingerprints=[...certs.matchAll(/^Signer #\d+ certificate SHA-256 digest: ([0-9a-f]+)$/gmi)].map(m=>m[1].toLowerCase());
if (fingerprints.length!==1 || fingerprints[0]!==signer || ![2,3].every(version=>new RegExp('Verified using v'+version+' scheme[^:\\n]*: true').test(certs))) throw Error('APK signer mismatch or missing v2/v3 signature');
execute(join(tools,'zipalign'),['-c','-P','16','4',apk]);
const badging=execute(join(tools,'aapt'),['dump','badging',apk]);
const pkg=badging.match(/^package: name='([^']+)' versionCode='(\d+)' versionName='([^']+)'/m);
if (!pkg || pkg[1]!=='uz.choylashamiz.app' || Number(pkg[2])<=5 || /^application-debuggable/m.test(badging)) throw Error('Not production package or version');
const profile=JSON.parse(execute('unzip',['-p',apk,'assets/public/app/build-profile.json']));
if (profile.androidSourceRevision!==androidSha || profile.dirty!==false ||
    execute('git',['rev-parse','HEAD']).trim()!==androidSha) throw Error('Android source revision mismatch');
process.env.CHOY_RC3_BACKEND_REVISION=backendContractSha;
execute(process.execPath,['scripts/build-v2.mjs']);
await verifyArchive('www',apk);
const upstream=JSON.parse(readFileSync(profile.schema===2?'upstream-v2.json':'upstream.json','utf8'));
if(profile.schema===2&&(profile.backendContractRevision!==backendContractSha||pkg[3]!=='2.0.0-rc.4'||
    Number(pkg[2])!==13||profile.releaseCandidate!==true||profile.telegramIndependentAttempt!==true)) {
  throw Error('V2 candidate contract mismatch');
}
if (profile.qa!==false || typeof profile.telegramNativeHandoff!=='boolean' || profile.embeddedWebRevision!==upstream.revision) throw Error('Build profile mismatch');
const manifest={schema:1,apkSha256:sha(apk),sourceArchiveSha256:sha(sourceZip),embeddedWebRevision:profile.embeddedWebRevision,backendContractRevision:backendContractSha,androidSourceRevision:androidSha,packageName:pkg[1],versionCode:Number(pkg[2]),versionName:pkg[3],minSdk:Number(badging.match(/^sdkVersion:'(\d+)'/m)?.[1]),targetSdk:Number(badging.match(/^targetSdkVersion:'(\d+)'/m)?.[1]),signerSha256:signer,features:{qa:profile.qa,telegramNativeHandoff:profile.telegramNativeHandoff,telegramIndependentAttempt:profile.telegramIndependentAttempt},signatureAndAlignmentVerified:true};
if (!Number.isInteger(manifest.minSdk)||!Number.isInteger(manifest.targetSdk))throw Error('Missing SDK metadata');
if(profile.schema===2)Object.assign(manifest,{releaseCandidate:true,backendDeploymentState:'verify_exact_revision_before_installing',installGuidance:'Owner-only candidate. The actual Redmi Telegram return and session acceptance remain unverified; do not treat as a public stable release.'});
console.log(JSON.stringify(manifest,null,2));
