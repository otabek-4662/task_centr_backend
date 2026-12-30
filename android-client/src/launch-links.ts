type Link={url:string};
interface LinkSource {
  addListener(event:'appUrlOpen',listener:(event:Link)=>void):Promise<unknown>;
  getLaunchUrl():Promise<Link|undefined>;
}
export async function attachLaunchLinks(app:LinkSource,deliver:(url:string)=>unknown){
  let starting=true;
  const seen=new Set<string>();
  const accept=(link?:Link)=>{
    const url=link?.url;if(typeof url!=='string'||!url)return;
    if(starting){if(seen.has(url))return;seen.add(url);}
    // Delivery is owned by the authenticated/parsing shell; never log URL secrets.
    void deliver(url);
  };
  try{await app.addListener('appUrlOpen',accept);}catch{/* cold URL fallback */}
  try{accept(await app.getLaunchUrl());}catch{/* no launch URL */}
  finally{starting=false;seen.clear();}
}
