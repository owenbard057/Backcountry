package com.owenbard.backcountry_wilds;

import java.lang.reflect.*;

/** Analytical operator/coordinate contracts run without booting Minecraft or sampling worlds. */
public final class AdvancedFieldChecks {
    private static Class<?> fields, surface, density, contextType;
    private static Object context;
    private static void close(double actual,double expected,String label) {
        if(!Double.isFinite(actual)||Math.abs(actual-expected)>1e-9)throw new AssertionError(label+": "+actual+" != "+expected);
    }
    private static Object call(String name,Class<?>[] types,Object...args)throws Exception{return fields.getMethod(name,types).invoke(null,args);}
    private static Object constant(double value)throws Exception{return call("constant",new Class<?>[]{double.class},value);}
    private static double at(Object field,double x,double z)throws Exception{return (double)surface.getMethod("sample",double.class,double.class,contextType).invoke(field,x,z,context);}
    private static Object binary(String op,Object a,Object b)throws Exception{return call(op,new Class<?>[]{surface,surface},a,b);}
    public static void run()throws Exception {
        try {fields=Class.forName("com.owenbard.backcountry_wilds.terrain.fields.FieldOps");}
        catch(ClassNotFoundException e){throw new AssertionError("Composable terrain field framework is missing",e);}
        surface=Class.forName("com.owenbard.backcountry_wilds.terrain.fields.SurfaceField");
        density=Class.forName("com.owenbard.backcountry_wilds.terrain.fields.DensityField");
        contextType=Class.forName("com.owenbard.backcountry_wilds.terrain.fields.FieldContext");context=contextType.getField("BASE").get(null);
        Object a=constant(3),b=constant(2);
        for(double coordinate:new double[]{0,-1024.5,1024,30_000_000}) {
            close(at(binary("add",a,b),coordinate,-17),5,"add");
            close(at(binary("subtract",a,b),coordinate,-17),1,"subtract");
            close(at(binary("multiply",a,b),coordinate,-17),6,"multiply");
            close(at(binary("min",a,b),coordinate,-17),2,"min");
            close(at(binary("max",a,b),coordinate,-17),3,"max");
        }
        close(at(call("smoothMin",new Class<?>[]{surface,surface,double.class},a,a,4d),0,0),2,"smoothMin equal fields");
        close(at(call("smoothMax",new Class<?>[]{surface,surface,double.class},a,a,4d),0,0),4,"smoothMax equal fields");
        close(at(call("clamp",new Class<?>[]{surface,double.class,double.class},a,0d,1d),0,0),1,"clamp");
        close(at(call("lerp",new Class<?>[]{surface,surface,surface},a,b,constant(.25)),0,0),2.75,"lerp");
        close(at(call("remap",new Class<?>[]{surface,double.class,double.class,double.class,double.class},constant(.5),0d,1d,10d,20d),0,0),15,"remap");
        close(at(call("power",new Class<?>[]{surface,double.class},b,3d),0,0),8,"power");
        close(at(call("abs",new Class<?>[]{surface},constant(-3)),0,0),3,"abs");
        close(at(call("ridge",new Class<?>[]{surface},constant(-.25)),0,0),.75,"ridge");
        close(at(binary("mask",a,constant(.25)),0,0),.75,"mask");
        Object coordinates=Proxy.newProxyInstance(surface.getClassLoader(),new Class<?>[]{surface},(proxy,method,args)->(double)args[0]+2*(double)args[1]);
        Object warped=call("domainWarp",new Class<?>[]{surface,surface,surface,double.class},coordinates,constant(1),constant(-2),3d);
        close(at(warped,-17,64),102,"domain warp samples shifted coordinates");
        Object volume=call("densityConstant",new Class<?>[]{double.class},7d);
        close((double)density.getMethod("sample",double.class,double.class,double.class,contextType).invoke(volume,-16d,73d,128d,context),7,"3D density");
        try {constant(Double.NaN);throw new AssertionError("Non-finite field constant accepted");}
        catch(InvocationTargetException e){if(!(e.getCause() instanceof IllegalArgumentException))throw e;}
        System.out.println("PASS composable fields: analytical operators, warped coordinates, negative/far coordinates, true3D sampling and finite constants");
    }
    public static void main(String[] args)throws Exception{run();}
}
