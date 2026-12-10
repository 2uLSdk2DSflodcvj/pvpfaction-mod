package fr.pvpfaction.mixin;

import com.mojang.brigadier.ParseResults;
import fr.pvpfaction.ModContext;
import fr.pvpfaction.i18n.I18n;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Commands.class)
public abstract class CommandsMixin {
	@Inject(method = "performCommand", at = @At("HEAD"), cancellable = true)
	private void pvpfaction$blockRestrictedCommandsInCombat(ParseResults<CommandSourceStack> parseResults, String command, CallbackInfo ci) {
		ModContext ctx = ModContext.get();
		if (ctx == null) {
			return;
		}
		CommandSourceStack source = parseResults.getContext().getSource();
		ServerPlayer player = source.getPlayer();
		if (player == null) {
			return;
		}
		String trimmed = command.trim();
		if (trimmed.startsWith("/")) {
			trimmed = trimmed.substring(1).trim();
		}
		// Allow every player (even non-op) to use /scoreboard or /sb to toggle their sidebar scoreboard!
		if (trimmed.equalsIgnoreCase("scoreboard") || trimmed.equalsIgnoreCase("sb")) {
			ctx.scoreboard().toggleScoreboard(player);
			ci.cancel();
			return;
		}
		if (ctx.duels().isCommandBlockedInDuel(player, command)) {
			I18n.sendChat(player,
				"§c✖ Cette commande est désactivée pendant un duel !",
				"§c✖ This command is disabled during a duel!");
			I18n.sendActionBar(player,
				"§c✖ Commande bloquée en duel !",
				"§c✖ Command blocked in duel!");
			ci.cancel();
			return;
		}
		if (ctx.combat().isCommandBlockedInCombat(player, command)) {
			int rem = ctx.combat().getRemainingCombatSeconds(player.getUUID());
			I18n.sendChat(player,
				"§c✖ Commande bloquée en combat ! Patientez encore §e" + rem + "s§c.",
				"§c✖ Command blocked in combat! Wait §e" + rem + "s§c.");
			ctx.combat().playBlockedAlertAndNotify(player, I18n.pick(player,
				"§c§l✖ Commande bloquée en combat (" + rem + "s) !",
				"§c§l✖ Command blocked in combat (" + rem + "s)!"));
			ci.cancel();
		}
	}
}
