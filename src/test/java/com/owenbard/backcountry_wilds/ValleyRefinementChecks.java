package com.owenbard.backcountry_wilds;
import com.owenbard.backcountry_wilds.terrain.landforms.AdvancedDivideLandform;
import com.owenbard.backcountry_wilds.terrain.profiles.AdvancedTerrainProfile;
import com.owenbard.backcountry_wilds.terrain.detail.MountainValleyRelief;
import com.owenbard.backcountry_wilds.terrain.TerrainStyle;
public final class ValleyRefinementChecks {
    private static void check(boolean v,String m){if(!v)throw new AssertionError(m);}
    public static void run(){
        for(long seed:new long[]{42,8675309,-271828}){
            var p=AdvancedTerrainProfile.divide();var primary=new AdvancedDivideLandform(seed,p,AdvancedDivideLandform.Stage.PRIMARY);
            var old=new AdvancedDivideLandform(seed,p,AdvancedDivideLandform.Stage.VALLEYS);
            var next=new AdvancedDivideLandform(seed,p,AdvancedDivideLandform.Stage.VALLEYS,true);
            double a=0,b=0;int changed=0;
            for(int x=-2048;x<=2048;x+=64)for(int z=-2048;z<=2048;z+=64){
                double top=primary.fieldsAt(x,z).height(),before=old.fieldsAt(x,z).height(),after=next.fieldsAt(x,z).height();
                if(top>400||top-before<2)continue;
                check(after>=before&&after<=top,"Valley moderation moved a ridge or deepened a trough");a+=top-before;b+=top-after;changed++;
            }
            check(changed>50&&Math.abs(b/a-.84)<.002,"Major glacial cuts were not moderated");
            var walls=new MountainValleyRelief(seed);double min=999,max=-999;int joints=0;
            for(int x=-512;x<=512;x+=4)for(int z=-256;z<=256;z+=8){
                double h=walls.sampleAt(x,z,280,.7,.8,.5,0,TerrainStyle.NORTHERN_DIVIDE);min=Math.min(min,h);max=Math.max(max,h);if(h<-3)joints++;
                check(walls.sampleAt(x,z,280,.7,.8,.5,1,TerrainStyle.NORTHERN_DIVIDE)==0,"Valley detail cut a protected reservoir");
                check(walls.sampleAt(x,z,150,.02,.8,1,0,TerrainStyle.NORTHERN_DIVIDE)==0,"Valley detail roughened a broad flat floor");
            }
            check(max-min>6&&joints>50,"Valley sides lack interrupted fractures and ribs");
            System.out.println("PASS valley cuts seed="+seed+" ratio="+b/a+" samples="+changed+" wallRange="+(max-min)+" jointSamples="+joints);
        }
    }
}
