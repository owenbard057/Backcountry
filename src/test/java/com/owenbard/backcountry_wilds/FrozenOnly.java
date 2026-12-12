package com.owenbard.backcountry_wilds;
/** Developer-only: the frozen alpha.6 fixture check in a fresh JVM. */
public final class FrozenOnly{private FrozenOnly(){}
 public static void main(String[] a)throws Exception{net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();com.owenbard.backcountry_wilds.province.ProvinceRegistry.bootstrap();FrozenNorthernChecks.run(false);}}
