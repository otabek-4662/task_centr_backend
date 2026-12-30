import type { CapacitorConfig } from '@capacitor/cli';
const config: CapacitorConfig = {
  appId:'uz.choylashamiz.app', appName:'CHOYLASHAMIZ', webDir:'www',
  loggingBehavior:'none', backgroundColor:'#010815',
  server:{hostname:'localhost',androidScheme:'https',cleartext:false},
  android:{allowMixedContent:false,webContentsDebuggingEnabled:false,loggingBehavior:'none'},
  plugins:{CapacitorHttp:{disabled:true},CapacitorCookies:{disabled:true},SystemBars:{insetsHandling:"native",style:"DARK"}}
};
export default config;
