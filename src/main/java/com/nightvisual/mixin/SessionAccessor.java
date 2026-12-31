package com.nightvisual.mixin;

import com.mojang.authlib.minecraft.UserApiService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import net.minecraft.client.Minecraft;
import net.minecraft.client.User;
import net.minecraft.client.gui.screens.social.PlayerSocialManager;
import net.minecraft.client.multiplayer.ProfileKeyPairManager;
import net.minecraft.client.multiplayer.chat.report.ReportingContext;
import net.minecraft.client.telemetry.ClientTelemetryManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.CompletableFuture;

/** Всё, что в игре привязано к аккаунту: нужно для смены ника из главного меню. */
@Mixin(Minecraft.class)
public interface SessionAccessor {
	@Accessor("user") User nv$user();
	@Mutable @Accessor("user") void nv$setUser(User user);

	@Accessor("profileFuture") CompletableFuture<ProfileResult> nv$profile();
	@Mutable @Accessor("profileFuture") void nv$setProfile(CompletableFuture<ProfileResult> profile);

	@Accessor("userApiService") UserApiService nv$api();
	@Mutable @Accessor("userApiService") void nv$setApi(UserApiService api);

	@Accessor("userPropertiesFuture") CompletableFuture<UserApiService.UserProperties> nv$properties();
	@Mutable @Accessor("userPropertiesFuture") void nv$setProperties(CompletableFuture<UserApiService.UserProperties> properties);

	@Accessor("playerSocialManager") PlayerSocialManager nv$social();
	@Mutable @Accessor("playerSocialManager") void nv$setSocial(PlayerSocialManager social);

	@Accessor("telemetryManager") ClientTelemetryManager nv$telemetry();
	@Mutable @Accessor("telemetryManager") void nv$setTelemetry(ClientTelemetryManager telemetry);

	@Accessor("profileKeyPairManager") ProfileKeyPairManager nv$keys();
	@Mutable @Accessor("profileKeyPairManager") void nv$setKeys(ProfileKeyPairManager keys);

	@Accessor("reportingContext") ReportingContext nv$reporting();
	@Mutable @Accessor("reportingContext") void nv$setReporting(ReportingContext reporting);
}
