package org.riftdeck.app;

import java.util.HashMap;
import java.util.Map;

/** Profile-local menu layout serialization; defaults retain screen-relative edges. */
final class MenuLayoutStorage {
    private static int number(Map<String, ?> values, String key, int fallback) {
        Object v=values.get(key); return v instanceof Integer ? (Integer)v : fallback;
    }
    static TouchLayout read(Map<String, ?> values) {
        TouchLayout out=new TouchLayout(true);
        out.globalOpacity=Math.max(5,Math.min(100,number(values,"menu_layout.opacity",35)));
        for(int i=0;i<out.count();i++) {
            String key="menu_layout."+TouchLayout.MENU_NAMES[i];
            int x=number(values,key+".x",-1),y=number(values,key+".y",-1);
            out.x[i]=x<0 ? -1 : TouchLayout.clamp(x); out.y[i]=y<0 ? -1 : TouchLayout.clamp(y);
            out.scale[i]=Math.max(50,Math.min(200,number(values,key+".scale",100)));
            out.opacity[i]=Math.max(5,Math.min(100,number(values,key+".opacity",100)));
            Object enabled=values.get(key+".enabled"); out.enabled[i]=!(enabled instanceof Boolean) || (Boolean)enabled;
        }
        return out;
    }
    static Map<String,Object> write(TouchLayout value) {
        Map<String,Object> result=new HashMap<>();
        result.put("menu_layout.opacity",Math.max(5,Math.min(100,value.globalOpacity)));
        for(int i=0;i<value.count();i++) {
            String key="menu_layout."+TouchLayout.MENU_NAMES[i];
            result.put(key+".x",value.x[i]<0 ? -1 : TouchLayout.clamp(value.x[i]));
            result.put(key+".y",value.y[i]<0 ? -1 : TouchLayout.clamp(value.y[i]));
            result.put(key+".scale",Math.max(50,Math.min(200,value.scale[i])));
            result.put(key+".opacity",Math.max(5,Math.min(100,value.opacity[i])));
            result.put(key+".enabled",value.enabled[i]);
        }
        return result;
    }
}
