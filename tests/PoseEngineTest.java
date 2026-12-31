package com.armdownlock.module;

public final class PoseEngineTest {
    static final float[] VIEW={0,1,0}, DROP={1,0,0}, FACE_UP={0,0,1}, NEAR_DROP={0.98f,0.15f,0};
    static int checks;
    static void verify(boolean actual,boolean expected,String message){
        checks++; if(actual!=expected) throw new AssertionError(message+" expected "+expected+" got "+actual);
        System.out.println("PASS "+message);
    }
    static PoseEngine fresh(){PoseEngine p=new PoseEngine(VIEW,DROP,18,900);p.reset(0);return p;}
    static boolean stream(PoseEngine p,long first,long last,float[] pose){
        boolean triggered=false; for(long t=first;t<=last;t+=100)triggered|=p.update(t,pose);return triggered;
    }
    public static void main(String[] args){
        PoseEngine p=fresh();
        verify(stream(p,0,6000,DROP),false,"wake in lowered posture never locks");
        p=fresh();
        verify(stream(p,0,6000,VIEW),false,"normal viewing never locks");
        verify(stream(p,6100,6600,DROP),false,"brief tilt does not lock");
        verify(stream(p,6700,7300,VIEW),false,"return to viewing cancels dwell");
        verify(stream(p,7400,8500,NEAR_DROP),true,"raised-to-lowered transition locks after dwell");
        verify(stream(p,8600,12000,DROP),false,"same pose does not lock again");
        p=fresh();stream(p,0,3000,VIEW);
        verify(stream(p,3100,4200,FACE_UP),false,"face-up posture does not match target");
        p=fresh();stream(p,0,3000,VIEW);
        verify(stream(p,3100,14500,FACE_UP),false,"unrelated pose does not lock");
        verify(stream(p,14600,16100,DROP),false,"expired arm window does not lock");
        p=fresh();stream(p,0,3000,VIEW);stream(p,3100,3500,DROP);
        verify(stream(p,4500,6500,DROP),false,"sensor gap cancels partial dwell and arm");
        p=fresh();stream(p,0,1500,VIEW);
        verify(stream(p,1600,3000,DROP),false,"wake grace prevents immediate lock");
        boolean rejected=false;
        try{new PoseEngine(VIEW,new float[]{0,0.99f,0.1f},18,900);}catch(IllegalArgumentException e){rejected=true;}
        verify(rejected,true,"nearly identical calibration is rejected");
        GravityFilter f=new GravityFilter();
        verify(f.add(0,0,0,false)==null,true,"invalid acceleration ignored");
        verify(f.add(9.81f,0,0,true)!=null,true,"gravity sensor accepted");
        System.out.println("All "+checks+" checks passed.");
    }
}
