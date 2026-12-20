package net.minecraft.client.gui.screens;

import com.mojang.logging.LogUtils;
import io.netty.channel.ChannelFuture;
import java.net.InetSocketAddress;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import javax.annotation.Nullable;
import net.minecraft.DefaultUncaughtExceptionHandler;
import net.minecraft.Util;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.chat.report.ReportEnvironment;
import net.minecraft.client.multiplayer.resolver.ResolvedServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.multiplayer.resolver.ServerNameResolver;
import net.minecraft.client.quickplay.QuickPlay;
import net.minecraft.client.quickplay.QuickPlayLog;
import net.minecraft.network.Connection;
import net.minecraft.network.ConnectionProtocol;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.handshake.ClientIntentionPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import org.slf4j.Logger;

/** 原版 ConnectScreen 的替换版：保留连接/取消逻辑，渲染改为钢铁战役加载动画（该类加载早于 mixin 配置，只能整体替换）。 */
public class ConnectScreen extends Screen {
    private static final AtomicInteger f_95682_ = new AtomicInteger(0);
    static final Logger f_95683_ = LogUtils.getLogger();
    private static final long f_169261_ = 2000L;
    static final Component f_290019_ = Component.m_237115_("connect.aborted");
    public static final Component f_169260_ = Component.m_237110_("disconnect.genericReason", Component.m_237115_("disconnect.unknownHost"));
    @Nullable volatile Connection f_95684_;
    @Nullable ChannelFuture f_290020_;
    volatile boolean f_95685_;
    final Screen f_95686_;
    private Component f_95687_ = Component.m_237115_("connect.connecting");
    private long f_95688_ = -1L;
    final Component f_278471_;

    private ConnectScreen(Screen parent, Component status) {
        super(GameNarrator.f_93310_);
        this.f_95686_ = parent;
        this.f_278471_ = status;
    }

    public static void m_278792_(Screen parent, Minecraft mc, ServerAddress addr, ServerData data, boolean quickPlay) {
        if (mc.f_91080_ instanceof ConnectScreen) {
            f_95683_.error("Attempt to connect while already connecting");
            return;
        }
        ConnectScreen cs = new ConnectScreen(parent, quickPlay ? QuickPlay.f_278484_ : CommonComponents.f_130661_);
        mc.m_91399_();
        mc.m_193588_();
        mc.m_239476_(ReportEnvironment.m_238998_(data != null ? data.f_105363_ : addr.m_171863_()));
        mc.m_278644_().m_278642_(QuickPlayLog.Type.MULTIPLAYER, data.f_105363_, data.f_105362_);
        mc.m_91152_(cs);
        cs.m_247688_(mc, addr, data);
    }

    private void m_247688_(final Minecraft mc, final ServerAddress addr, final @Nullable ServerData data) {
        f_95683_.info("Connecting to {}, {}", addr.m_171863_(), addr.m_171866_());
        Thread t = new Thread("Server Connector #" + f_95682_.incrementAndGet()) {
            @Override
            public void run() {
                InetSocketAddress isa = null;
                try {
                    if (ConnectScreen.this.f_95685_) return;
                    Optional<InetSocketAddress> opt = ServerNameResolver.f_171881_.m_171890_(addr).map(ResolvedServerAddress::m_142641_);
                    if (ConnectScreen.this.f_95685_) return;
                    if (opt.isEmpty()) {
                        mc.execute(() -> mc.m_91152_(new DisconnectedScreen(ConnectScreen.this.f_95686_, ConnectScreen.this.f_278471_, f_169260_)));
                        return;
                    }
                    isa = opt.get();
                    Connection conn = new Connection(PacketFlow.CLIENTBOUND);
                    synchronized (ConnectScreen.this) {
                        if (ConnectScreen.this.f_95685_) return;
                        ConnectScreen.this.f_290020_ = Connection.m_290025_(isa, mc.f_91066_.m_92175_(), conn);
                    }
                    ConnectScreen.this.f_290020_.syncUninterruptibly();
                    synchronized (ConnectScreen.this) {
                        if (ConnectScreen.this.f_95685_) {
                            conn.m_129507_(f_290019_);
                            return;
                        }
                        ConnectScreen.this.f_95684_ = conn;
                    }
                    ConnectScreen.this.f_95684_.m_129505_(new ClientHandshakePacketListenerImpl(ConnectScreen.this.f_95684_, mc, data, ConnectScreen.this.f_95686_, false, null, ConnectScreen.this::m_95717_));
                    ConnectScreen.this.f_95684_.m_129512_(new ClientIntentionPacket(isa.getHostName(), isa.getPort(), ConnectionProtocol.LOGIN));
                    ConnectScreen.this.f_95684_.m_129512_(new ServerboundHelloPacket(mc.m_91094_().m_92546_(), Optional.ofNullable(mc.m_91094_().m_240411_())));
                } catch (Exception e) {
                    if (ConnectScreen.this.f_95685_) return;
                    Throwable cause = e.getCause();
                    Exception ex = cause instanceof Exception ? (Exception) cause : e;
                    f_95683_.error("Couldn't connect to server", e);
                    String msg = isa == null ? ex.getMessage() : ex.getMessage().replaceAll(isa.getHostName() + ":" + isa.getPort(), "").replaceAll(isa.toString(), "");
                    mc.execute(() -> mc.m_91152_(new DisconnectedScreen(ConnectScreen.this.f_95686_, ConnectScreen.this.f_278471_, Component.m_237110_("disconnect.genericReason", msg))));
                }
            }
        };
        t.setUncaughtExceptionHandler(new DefaultUncaughtExceptionHandler(f_95683_));
        t.start();
    }

    private void m_95717_(Component c) {
        this.f_95687_ = c;
    }

    @Override
    public void m_86600_() {
        if (this.f_95684_ != null) {
            if (this.f_95684_.m_129536_()) this.f_95684_.m_129483_();
            else this.f_95684_.m_129541_();
        }
    }

    @Override
    public boolean m_6913_() {
        return false;
    }

    @Override
    protected void m_7856_() {
        this.m_142416_(Button.m_253074_(CommonComponents.f_130656_, b -> {
            ConnectScreen cs = this;
            synchronized (cs) {
                this.f_95685_ = true;
                if (this.f_290020_ != null) {
                    this.f_290020_.cancel(true);
                    this.f_290020_ = null;
                }
                if (this.f_95684_ != null) this.f_95684_.m_129507_(f_290019_);
            }
            this.f_96541_.m_91152_(this.f_95686_);
        }).m_252987_(this.f_96543_ / 2 - 100, this.f_96544_ / 4 + 120 + 12, 200, 20).m_253136_());
    }

    @Override
    public void m_88315_(GuiGraphics gg, int mx, int my, float partial) {
        // 钢铁战役加载动画；「取消连接」按钮由 Screen 子控件命中，绘制位置与下方按钮一致
        steel.client.SteelWorldLoading.renderJoining(gg, "正在加入战场", true, mx, my);
    }
}
