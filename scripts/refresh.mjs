// Maintainer-only snapshot export. Use a trusted SmartFrameLab web checkout.
import {writeFile} from 'node:fs/promises';
import {resolve} from 'node:path';
import {pathToFileURL} from 'node:url';
import assert from 'node:assert/strict';
const web=process.argv[2];
if (!web) throw Error('Pass the path to the web repository');
const load=name=>import(pathToFileURL(resolve(web,'src/data',name+'.ts')));
const {models, wifiGuide}=await load('wifiGuide');
const {routers, stages, outcomes, interpret}=await load('wifiDoctor');
const results={};
assert.equal(stages.length,3);
assert.equal(outcomes.length,4);
for(const i of outcomes.keys()) for(const j of outcomes.keys()) for(const k of outcomes.keys())
  results[[i,j,k].join('')]=interpret([i,j,k]).replace('this browser','your phone');
const devices=models.map(([name,band])=>{
  assert(['single','dual','unknown','listed24'].includes(band));
  return {name,band};
});
assert.equal(new Set(devices.map(d=>d.name)).size,devices.length);
const data={version:2, checked:wifiGuide.updated,devices,routers:routers.map(([name])=>({name})),stages:stages.map(([name,tip])=>({name,tip})),outcomes,results};
await writeFile(new URL('../shared/catalog.json',import.meta.url), JSON.stringify(data,null,2)+'\n');
