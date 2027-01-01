import {createHash} from 'node:crypto';
import {readFileSync, readdirSync, statSync} from 'node:fs';
import {join, sep, resolve} from 'node:path';
import {fileURLToPath} from 'node:url';
import {promisify} from 'node:util';
import yauzl from 'yauzl';

const hash = bytes => createHash('sha256').update(bytes).digest('hex');
function tree(root) {
  const files = new Map();
  for (const name of readdirSync(root,{recursive:true})) {
    const file = join(root,name);
    if (statSync(file).isFile()) files.set(name.split(sep).join('/'),hash(readFileSync(file)));
  }
  return files;
}
function compare(root, actual) {
  const expected = tree(root);
  for (const name of ['cordova.js','cordova_plugins.js']) expected.set(name,hash(''));
  const names = new Set([...expected.keys(),...actual.keys()]);
  const mismatch = [...names].filter(name=>expected.get(name)!==actual.get(name));
  if (mismatch.length) throw Error('Android asset mismatch: '+mismatch.join(', ')+'. Run npm run sync.');
  console.log('Verified '+expected.size+' Android assets (SHA-256)');
}
export function verifyAssets(root, target) {
  compare(root,tree(target));
}
export async function verifyArchive(root, archive) {
  const prefix = archive.endsWith('.aab') ? 'base/assets/public/' : 'assets/public/';
  const zip = await promisify(yauzl.open)(archive,{lazyEntries:true});
  const actual = new Map();
  try {
    await new Promise((ok,fail)=>{
      zip.on('error',fail).on('end',ok).on('entry',entry=>{
        if (!entry.fileName.startsWith(prefix) || entry.fileName.endsWith('/')) return zip.readEntry();
        const name = entry.fileName.slice(prefix.length);
        if (actual.has(name)) return fail(Error('Duplicate asset: '+name));
        zip.openReadStream(entry,(error,stream)=>{
          if (error) return fail(error);
          const digest = createHash('sha256');
          stream.on('error',fail).on('data',bytes=>digest.update(bytes)).on('end',()=>{
            actual.set(name,digest.digest('hex'));
            zip.readEntry();
          });
        });
      });
      zip.readEntry();
    });
    compare(root,actual);
  } finally { zip.close(); }
}
if (process.argv[1] && fileURLToPath(import.meta.url) === resolve(process.argv[1])) {
  if (process.argv[2]) await verifyArchive('www',process.argv[2]);
  else verifyAssets('www','android/app/src/main/assets/public');
}
