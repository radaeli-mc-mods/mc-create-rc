#!/usr/bin/env node
// Solves the held item's display transforms (thirdperson_* and firstperson_*) so the transmitter in the hand is
// exactly the first frame of the equip animation: TransmitterRig.inHand (third person, the arm in vanilla's ITEM
// pose) and TransmitterRig.viewInHand (first person). The T1 and the T2 hang by their side; the T3 case hangs by its
// handle, in the middle of the hand (palm), the lid away from the leg (TransmitterShape.InHand). Keep the poses here in step with TransmitterRig and the
// grips with TransmitterShape, run it for a tier, and copy the printed values into that tier's .bbmodel display
// (maxError must stay near 0, in pixels); then export.
// node blockbench/transmitter-held-display.mjs <basic|intermediate|advanced>
const side=x=>({grip:[x,2,8],turn:[0,0,90],view:{at:[0.4,-0.38,-0.8],turn:[40,-18,0],point:[8,6,6]}});
const TIER={basic:side(15.5),intermediate:side(16.5),
  advanced:{grip:[8,3.5,-0.5],turn:[90,90,0],palm:2,view:{at:[0.48,-0.21,-0.83],turn:[95,-58,0],point:[8,3.5,-0.5]}}}[process.argv[2]];
if(!TIER){console.error('usage: node blockbench/transmitter-held-display.mjs <basic|intermediate|advanced>');process.exit(1);}
const r=d=>d*Math.PI/180, D=a=>a*180/Math.PI;
const mul=(A,B)=>A.map((row,i)=>B[0].map((_,j)=>row.reduce((s,_,k)=>s+A[i][k]*B[k][j],0)));
const ap=(M,v)=>M.map(row=>row[0]*v[0]+row[1]*v[1]+row[2]*v[2]);
const T=M=>M[0].map((_,j)=>M.map(row=>row[j]));
const Rx=a=>[[1,0,0],[0,Math.cos(a),-Math.sin(a)],[0,Math.sin(a),Math.cos(a)]];
const Ry=a=>[[Math.cos(a),0,Math.sin(a)],[0,1,0],[-Math.sin(a),0,Math.cos(a)]];
const Rz=a=>[[Math.cos(a),-Math.sin(a),0],[Math.sin(a),Math.cos(a),0],[0,0,1]];
const add=(a,b)=>a.map((x,i)=>x+b[i]), sub=(a,b)=>a.map((x,i)=>x-b[i]), sc=(a,s)=>a.map(x=>x*s);
const F=[[-1,0,0],[0,-1,0],[0,0,1]];
const P=[8,6,6], SCALE=0.55, VIEW_SCALE=SCALE*0.9375/16;
const place=(pitch,yaw,roll)=>mul(Rz(r(roll)),mul(Ry(r(yaw)),Rx(r(pitch))));
const xyz=([a,b,c])=>mul(Rx(r(a)),mul(Ry(r(b)),Rz(r(c))));
function euler(R){const b=Math.asin(Math.max(-1,Math.min(1,R[0][2])));const a=Math.atan2(-R[1][2],R[2][2]);const c=Math.atan2(-R[0][1],R[0][0]);return [a,b,c].map(x=>+D(x).toFixed(3))}
const ARMX=-Math.PI/10;
const flip=(p,right)=>right?p:[16-p[0],p[1],p[2]];
const turned=([p,y,z],right)=>right?place(p,y,z):place(p,-y,-z);
const grip=right=>flip(TIER.grip,right);
// ---- third person
function tpChain(right,disp,m){ // vanilla, entity px
  const Pv=[right?-5:5,2,0], Rarm=Rx(ARMX), Mh=mul(Rx(r(-90)),Ry(r(180)));
  const o=[right?1:-1,2,-10];
  const t=[right?disp.t[0]:-disp.t[0],disp.t[1],disp.t[2]];
  const rot=right?disp.r:[disp.r[0],-disp.r[1],-disp.r[2]];
  const Rd=xyz(rot);
  return add(Pv,ap(mul(Rarm,Mh),add(add(o,t),ap(Rd,sc(sub(m,[8,8,8]),disp.s)))));
}
const handRig=right=>{const Pv=[right?-5:5,2,0];const o=[right?1:-1,2-(TIER.palm??0),-10];const e=add(Pv,ap(mul(Rx(ARMX),mul(Rx(r(-90)),Ry(r(180)))),o));return ap(F,e)};
function inHand(right){ const Rp=turned(TIER.turn,right); const A=sub(handRig(right),ap(Rp,sc(sub(grip(right),P),SCALE))); return {A,Rp}; }
function desired(right,m){const {A,Rp}=inHand(right);return ap(F,add(A,ap(Rp,sc(sub(m,P),SCALE))));}
const Mh=mul(Rx(ARMX),mul(Rx(r(-90)),Ry(r(180))));
const RdTP=mul(T(Mh),mul(F,turned(TIER.turn,true)));
const tpDisp={r:euler(RdTP),s:SCALE,t:ap(RdTP,sc(sub([8,8,8],grip(true)),SCALE)).map((x,i)=>i===1?x-(TIER.palm??0):x)};
// ---- first person
const viewInHand=right=>{const V=TIER.view,Rp=turned(V.turn,right),at=[right?V.at[0]:-V.at[0],V.at[1],V.at[2]];
  return {A:sub(at,ap(Rp,sc(sub(flip(V.point,right),P),VIEW_SCALE))),Rp};};
const S1=16*VIEW_SCALE;
const fpDisp=(()=>{const {A,Rp}=viewInHand(true);const base=[0.56*16,-0.52*16,-0.72*16];return {r:euler(Rp),s:S1,t:add(sub(sc(A,16),base),ap(Rp,sc(sub([8,8,8],P),S1)))}})();
function fpChain(right,disp,m){const base=[(right?0.56:-0.56)*16,-0.52*16,-0.72*16];const t=[right?disp.t[0]:-disp.t[0],disp.t[1],disp.t[2]];const rot=right?disp.r:[disp.r[0],-disp.r[1],-disp.r[2]];return add(add(base,t),ap(xyz(rot),sc(sub(m,[8,8,8]),disp.s)))}
function fpDesired(right,m){const {A,Rp}=viewInHand(right);return add(sc(A,16),ap(Rp,sc(sub(m,P),S1)))}
let err=0;for(const right of [true,false])for(const m of [[0,0,3],[16,4,13],[1,2,9],[15,0,4]]){
 err=Math.max(err,...sub(tpChain(right,tpDisp,m),desired(right,m)).map(Math.abs),...sub(fpChain(right,fpDisp,m),fpDesired(right,m)).map(Math.abs));}
const round=d=>({rotation:d.r.map(x=>+x.toFixed(2)),translation:d.t.map(x=>+x.toFixed(3)),scale:[d.s,d.s,d.s].map(x=>+x.toFixed(4))});
console.log(JSON.stringify({maxError:err,tp:round(tpDisp),fp:round(fpDisp),handRig:handRig(true).map(x=>+x.toFixed(3)),inHandA:inHand(true).A.map(x=>+x.toFixed(3))}));
