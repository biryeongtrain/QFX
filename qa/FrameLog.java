package com.coppergolem.visionclient.mixin;

import net.minecraft.client.Minecraft;
import java.io.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Isolated observation client ONLY. Record present-loop intervals, never alter the renderer. */
@Mixin(Minecraft.class)
public abstract class FrameLog {

    @Unique private long qfx$beginDraw,qfx$drawn,qfx$submitted,qfx$swapStart,qfx$presented,qfx$finished;
    @Unique private BufferedWriter qfx$slow, qfx$view;

    @Inject(method="renderFrame", at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/GameRenderer;render()V",shift=At.Shift.BEFORE))
    private void qfx$beginDraw(boolean level, CallbackInfo cb) {qfx$beginDraw=System.nanoTime();}

    @Inject(method="renderFrame", at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/GameRenderer;render()V",shift=At.Shift.AFTER))
    private void qfx$drawn(boolean level, CallbackInfo cb) {qfx$drawn=System.nanoTime();}

    @Inject(method="renderFrame", at=@At(value="INVOKE",target="Lcom/mojang/renderpearl/api/commands/CommandEncoder;submit()V",shift=At.Shift.AFTER))
    private void qfx$submitted(boolean level, CallbackInfo cb) {qfx$submitted=System.nanoTime();}

    @Inject(method="renderFrame", at=@At(value="INVOKE",target="Lcom/mojang/renderpearl/api/device/GpuSurface;present()V",shift=At.Shift.AFTER))
    private void qfx$presented(boolean level, CallbackInfo cb) {qfx$presented=System.nanoTime();}

    @Inject(method="renderFrame", at=@At("RETURN"))
    private void qfx$end(boolean level, CallbackInfo cb){qfx$finished=System.nanoTime();}
    @Unique private long qfx$last;
    @Unique private int qfx$limits;
    @Inject(method="renderFrame",at=@At(value="INVOKE",target="Lnet/minecraft/client/FramerateLimiter;limitDisplayFPS(I)V",shift=At.Shift.BEFORE))
    private void qfx$limiter(boolean level, CallbackInfo cb){qfx$limits++;}
    @Inject(method="renderFrame",at=@At(value="INVOKE",target="Lcom/mojang/renderpearl/api/device/GpuSurface;present()V",shift=At.Shift.BEFORE))
    private void qfx$swap(boolean level, CallbackInfo cb){qfx$swapStart=System.nanoTime();}
    @Unique private long qfx$eventStart, qfx$poll;
    @Inject(method="run",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/systems/RenderSystem;pollEvents(Lcom/mojang/blaze3d/platform/SDLEventHandler;)V",shift=At.Shift.BEFORE))
    private void qfx$beforePoll(CallbackInfo cb){qfx$eventStart=System.nanoTime();}
    @Inject(method="run",at=@At(value="INVOKE",target="Lcom/mojang/blaze3d/systems/RenderSystem;pollEvents(Lcom/mojang/blaze3d/platform/SDLEventHandler;)V",shift=At.Shift.AFTER))
    private void qfx$afterPoll(CallbackInfo cb){qfx$poll+=System.nanoTime()-qfx$eventStart;}
    @Unique private long qfx$flush;
    @Unique private BufferedWriter qfx$out;
    @Unique private long qfx$begin,qfx$until,qfx$next,qfx$try;
    @Unique private final java.util.concurrent.atomic.AtomicInteger qfx$queued=new java.util.concurrent.atomic.AtomicInteger();
    @Unique private final java.util.concurrent.ExecutorService qfx$io=java.util.concurrent.Executors.newFixedThreadPool(4,Thread.ofPlatform().daemon().factory());
    @Unique private long qfx$period=33333333L;
    @Unique private void qfx$record(long now){
        if(now>qfx$try && now>=qfx$until){
            qfx$try=now+200000000L;
            File trigger=new File("record-once");
            if(trigger.delete()){
                qfx$period=new File("capture-60").exists()?16666667L:33333333L;
                new File("movie").mkdirs();
                qfx$begin=now;qfx$until=now+8600000000L;qfx$next=now;
            }
        }
        if(now>=qfx$until||now<qfx$next||qfx$queued.get()>9)return;
        qfx$next=Math.max(qfx$next+qfx$period,now+qfx$period/3);
        qfx$queued.incrementAndGet();
        var file=new File("movie/"+(System.currentTimeMillis())+".rgba");
        var mc=(Minecraft)(Object)this;
        net.minecraft.client.Screenshot.takeScreenshot(mc.gameRenderer.mainRenderTarget(),image->qfx$io.submit(()->{
            try(image; var stream=new java.io.FileOutputStream(file)){
                var buffer=image.getPixelBytes();
                while(buffer.hasRemaining())stream.getChannel().write(buffer);
            }
            catch(IOException e){throw new UncheckedIOException(e);}
            finally{qfx$queued.decrementAndGet();}
        }));
    }
    @Inject(method="renderFrame", at=@At("HEAD"))
    private void qfx$sample(boolean renderLevel, CallbackInfo cb) {
        long now=System.nanoTime();
        try {
            if(qfx$slow==null) {
                qfx$view=new BufferedWriter(new FileWriter("qfx-view.csv"));
                qfx$view.write("utc,width,height,yaw,pitch,active,limit,limiterCalls,overlay,screen,entities,dimension,pollNs\n");
                qfx$slow=new BufferedWriter(new FileWriter("qfx-slow.csv"));
                qfx$slow.write("utc,total,prepare,draw,submit,preSwap,present,finish,between\n");
            }
            if(renderLevel && now-qfx$last>12000000L && qfx$beginDraw>=qfx$last && qfx$drawn>=qfx$beginDraw &&
                    qfx$submitted>=qfx$drawn && qfx$swapStart>=qfx$submitted && qfx$presented>=qfx$swapStart && qfx$finished>=qfx$presented && qfx$last!=0) {
                qfx$slow.write(System.currentTimeMillis()+","+(now-qfx$last)+","+(qfx$beginDraw-qfx$last)+","+(qfx$drawn-qfx$beginDraw)+","+(qfx$submitted-qfx$drawn)+","+(qfx$swapStart-qfx$submitted)+","+(qfx$presented-qfx$swapStart)+","+(qfx$finished-qfx$presented)+","+(now-qfx$finished)+"\n");
            }
            if(qfx$out==null) qfx$out=new BufferedWriter(new FileWriter("frames.csv"));
            if(qfx$last!=0 && renderLevel) {
                var mc=(Minecraft)(Object)this;
                var rt=mc.gameRenderer.mainRenderTarget();
                long utc=System.currentTimeMillis();
                qfx$out.write(utc+","+(now-qfx$last)+"\n");
                if (rt!=null && mc.player!=null)
                    qfx$view.write(utc+","+rt.width+","+rt.height+","+mc.player.getYRot()+","+mc.player.getXRot()+","+mc.isWindowActive()+","+mc.gameRenderer.gameRenderState().framerateLimit+","+qfx$limits+","+ (mc.gui.overlay()!=null)+","+(mc.gui.screen()!=null)+","+(mc.level==null?0:mc.level.getEntityCount())+","+mc.player.level().dimension().identifier()+","+qfx$poll+"\n");
            }
            if(now-qfx$flush>=1000000000L){qfx$out.flush();qfx$slow.flush();qfx$view.flush();qfx$flush=now;}
        } catch(IOException e) { throw new UncheckedIOException(e); }
        qfx$poll=0;qfx$last=now;
        if(renderLevel)qfx$record(now);
    }
}
