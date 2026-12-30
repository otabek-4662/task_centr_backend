package uz.choylashamiz.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class AppPolicyTest {
 @Test public void onlyPackagedAssets() {
    assertTrue(AppPolicy.local("https://localhost/",true));
    assertTrue(AppPolicy.local("https://localhost/app/ui-bind.js?v=3",false));
    for(String attempt:new String[]{"http://localhost/","https://localhost.evil/","https://evil@localhost/","https://localhost/_capacitor_file_/x","https://localhost/app/../user","file:///data","https://localhost/app/%2e%2e/config","https://localhost:443/app/mobile.js"})
      assertFalse(attempt,AppPolicy.local(attempt,false));
    assertFalse(AppPolicy.local("https://localhost/app/mobile.js",true));
 }
 @Test public void allowOnlyKnownBrowsers(){
    assertTrue(AppPolicy.external("https://t.me/abot?start=abc"));
    assertTrue(AppPolicy.external("https://task-centr-backend.onrender.com/api/v2/auth/telegram/authorize"));
    for(String input:new String[]{"http://t.me/","https://t.me@evil.example","https://t.me.evil/","https://t.me:443/","intent:app","javascript:1","https://task-centr-backend.onrender.com/admin"})assertFalse(input,AppPolicy.external(input));
 }
}
