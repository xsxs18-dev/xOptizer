package com.xsxs18.optimzer.test;

import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.minecraft.network.Connection;

import java.lang.reflect.Field;
import java.util.concurrent.TimeUnit;

/** Holds every packet from the server back for a while, like a real connection with ping. */
final class Lag {
    private Lag() {
    }

    static void add(Connection connection, int millis) {
        Channel channel = null;
        for (Field field : Connection.class.getDeclaredFields()) {
            if (field.getType() == Channel.class) {
                field.setAccessible(true);
                try {
                    channel = (Channel) field.get(connection);
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException(e);
                }
            }
        }
        if (channel == null) {
            throw new IllegalStateException("no channel in Connection");
        }
        channel.pipeline().addBefore("packet_handler", "xsoptimzer_test_lag", new ChannelInboundHandlerAdapter() {
            @Override
            public void channelRead(ChannelHandlerContext ctx, Object msg) {
                ctx.executor().schedule(() -> ctx.fireChannelRead(msg), millis, TimeUnit.MILLISECONDS);
            }
        });
    }
}
