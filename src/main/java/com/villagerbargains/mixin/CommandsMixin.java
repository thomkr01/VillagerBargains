package com.villagerbargains.mixin;

import com.villagerbargains.command.BargainCommands;
import net.minecraft.commands.Commands;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Consumer;

/**
 * Adds {@code /bargain} to every new command dispatcher (server start and {@code /reload}),
 * right after vanilla registers its own: the {@code Commands} constructor gets the registration
 * step as an argument, and this appends ours to it.
 * This replaces Fabric API's command callback, so the mod still runs without Fabric API.
 */
@Mixin(Commands.class)
public abstract class CommandsMixin {
    @ModifyVariable(method = "<init>", at = @At("HEAD"), argsOnly = true)
    private static Consumer<CommandDispatcher<CommandSourceStack>> villagerbargains$registerBargainCommand(
            Consumer<CommandDispatcher<CommandSourceStack>> registration) {
        return registration.andThen(BargainCommands::register);
    }
}
