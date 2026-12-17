import {type Desk,type Profile,profileSchema,empty} from './types';
import blank from './blank.json';
export function initialProfile(_person?:string,_photo=''):Profile {
  const p=structuredClone(blank.profile);
  const now=new Date();
  const fromNow=(n:number)=>new Date(Date.UTC(now.getUTCFullYear(),now.getUTCMonth()+n,1)).toISOString().slice(0,7);
  p.start=fromNow(1);p.grad=fromNow(6);
  return profileSchema.parse(p);
}
export function initial():Desk {return {...empty(),profile:initialProfile(),created:Date.now()}}
