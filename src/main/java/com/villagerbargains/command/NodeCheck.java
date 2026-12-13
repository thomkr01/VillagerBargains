package com.villagerbargains.command;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionSet;

import java.util.List;

/**
 * Passes for operators (level 2, like {@code /gamerule}) and for anyone granted one of the
 * permission nodes {@code villagerbargains:command/<node>}. Minecraft 26.4 only accepts a
 * {@link PermissionCheck} as a command requirement, not a plain predicate.
 */
record NodeCheck(List<String> nodes) implements PermissionCheck {
    static final MapCodec<NodeCheck> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.listOf().fieldOf("nodes").forGetter(NodeCheck::nodes)).apply(i, NodeCheck::new));

    private static Permission node(String name) {
        return Permission.Atom.create(Identifier.fromNamespaceAndPath("villagerbargains", "command/" + name));
    }

    @Override
    public boolean check(PermissionSet source) {
        return CommandPermissionLevels.LEVEL_GAMEMASTERS.check(source)
                || nodes.stream().anyMatch(name -> source.hasPermission(node(name)));
    }

    @Override
    public MapCodec<NodeCheck> codec() {
        return MAP_CODEC;
    }
}
