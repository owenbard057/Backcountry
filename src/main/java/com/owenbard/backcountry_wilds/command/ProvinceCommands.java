package com.owenbard.backcountry_wilds.command;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.*;
import net.minecraft.server.permissions.Permissions;
import com.owenbard.backcountry_wilds.province.ProvinceRegistry;
import com.owenbard.backcountry_wilds.worldgen.BackcountryChunkGenerator;

public final class ProvinceCommands {
    private ProvinceCommands() {}
    public static void register() {
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,environment)->dispatcher.register(Commands.literal("backcountry_wilds")
            .then(Commands.literal("provinces").executes(c->{
                c.getSource().sendSuccess(()->Component.literal("Backcountry provinces: "+String.join(", ",names(c.getSource()).toList())),false);return 1;
            }))
            .then(Commands.literal("where").executes(c->{
                var source=c.getSource();
                if(!(source.getLevel().getChunkSource().getGenerator() instanceof BackcountryChunkGenerator g)) {
                    source.sendFailure(Component.literal("This dimension does not use Backcountry."));return 0;
                }
                var pos=source.getPosition();source.sendSuccess(()->Component.literal(g.context().provinces.describeAt((int)Math.floor(pos.x),(int)Math.floor(pos.z))),false);return 1;
            }))
            .then(Commands.literal("coast").executes(c->{
                var source=c.getSource();if(!(source.getLevel().getChunkSource().getGenerator() instanceof BackcountryChunkGenerator g)||g.context().terrain.rainforest()==null){source.sendFailure(Component.literal("This world has no Ancient Rainforest provider."));return 0;}
                var pos=source.getPosition();int x=(int)Math.floor(pos.x),z=(int)Math.floor(pos.z);
                source.sendSuccess(()->Component.literal("Rainforest coast: "+g.context().terrain.rainforest().coastAt(x,z)+" / province "+g.context().surface.rainforestInfluence(x,z)+" / canopy "+g.context().vegetation.sampleAt(x,z).canopyDensity()),false);return 1;
            }))
            .then(Commands.literal("detail").requires(s->s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER)).executes(c->{
                var source=c.getSource();
                if(!(source.getLevel().getChunkSource().getGenerator() instanceof BackcountryChunkGenerator g)||g.context().environmentalDetails==null) {
                    source.sendFailure(Component.literal("Detail diagnostics require Backcountry environment revision 4."));return 0;
                }
                var pos=source.getPosition();int x=(int)Math.floor(pos.x),z=(int)Math.floor(pos.z);
                var engine=g.context().environmentalDetails;var context=engine.contextAt(x,z);
                source.sendSuccess(()->Component.literal("Detail context: "+context),false);
                for(var candidate:engine.inspectAt(x,z))source.sendSuccess(()->Component.literal(
                    candidate.x()+", "+candidate.z()+" "+(candidate.piece()==null?"no piece":candidate.piece().id())
                    +" — "+(candidate.accepted()?"accepted":candidate.rejection())),false);
                return 1;
            }))
            .then(Commands.literal("locate").requires(s->s.permissions().hasPermission(Permissions.COMMANDS_GAMEMASTER))
                .then(Commands.argument("province",StringArgumentType.word())
                    .suggests((c,b)->net.minecraft.commands.SharedSuggestionProvider.suggest(names(c.getSource()),b))
                    .executes(c->locate(c.getSource(),StringArgumentType.getString(c,"province"),null))
                    .then(Commands.literal("mountains").executes(c->locate(c.getSource(),StringArgumentType.getString(c,"province"),"mountains")))
                    .then(Commands.literal("cirque").executes(c->locate(c.getSource(),StringArgumentType.getString(c,"province"),"cirque")))
                    .then(Commands.literal("island").executes(c->locate(c.getSource(),StringArgumentType.getString(c,"province"),"island")))
                    .then(Commands.literal("volcano").executes(c->locate(c.getSource(),StringArgumentType.getString(c,"province"),"volcano")))))));
    }

    /** Province names this world can actually generate; merged provinces are left out. */
    private static java.util.stream.Stream<String> names(net.minecraft.commands.CommandSourceStack source) {
        if(source.getLevel().getChunkSource().getGenerator() instanceof BackcountryChunkGenerator g)
            return g.context().provinces.registeredProvinces().stream().filter(g.context().provinces::inUse).map(p->p.id().getPath());
        return ProvinceRegistry.all().stream().map(p->p.id().getPath());
    }

    private static int locate(net.minecraft.commands.CommandSourceStack source,String asked,String landmark) {
        String name=asked;
        if(!(source.getLevel().getChunkSource().getGenerator() instanceof BackcountryChunkGenerator g)) {
            source.sendFailure(Component.literal("This dimension does not use Backcountry."));return 0;
        }
        // Layout 9 merged Granite Highlands and Cascade Wilderness into the mountains (northern_divide).
        if(!g.context().provinces.registeredProvinces().stream().filter(p->p.id().getPath().equals(asked)).allMatch(g.context().provinces::inUse))name="northern_divide";
        if(landmark!=null) {
            String province=switch(landmark){case "mountains","cirque"->"northern_divide";default->"tropical_archipelago";};
            if(!name.equals(province)&&!(name.equals("cascade_wilderness")&&(landmark.equals("mountains")||landmark.equals("cirque")))) {
                source.sendFailure(Component.literal("Use /backcountry_wilds locate "+province+" "+landmark+" for this destination."));return 0;
            }
        }
        var pos=source.getPosition();
        var location=landmark==null?ProvinceLocator.find(g.context(),(int)Math.floor(pos.x),(int)Math.floor(pos.z),name):
            ProvinceLocator.find(g.context(),(int)Math.floor(pos.x),(int)Math.floor(pos.z),name,landmark);
        String target=name+(landmark==null?" province":" "+landmark);
        if(location.isEmpty()) {
            String hint="cirque".equals(landmark)?" Try /backcountry_wilds locate northern_divide mountains for a rock summit.":" Use /backcountry_wilds provinces to list names.";
            source.sendFailure(Component.literal("No "+target+" found within 65,536 blocks."+hint));return 0;
        }
        var p=location.get();
        var coordinates=Component.literal("["+p.x()+", "+p.y()+", "+p.z()+"]").withStyle(s->s.withColor(net.minecraft.ChatFormatting.GREEN)
            .withClickEvent(new ClickEvent.SuggestCommand("/tp @s "+p.x()+" "+p.y()+" "+p.z())));
        source.sendSuccess(()->Component.literal(target+" near ").append(coordinates).append(" — click to prepare teleport"),false);return 1;
    }
}
