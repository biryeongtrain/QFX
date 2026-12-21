import net.minecraft.network.protocol.game.GameProtocols;
import net.minecraft.network.protocol.configuration.ConfigurationProtocols;
import net.minecraft.network.protocol.login.LoginProtocols;
import net.minecraft.network.ProtocolInfo;
public class PacketTable {
    public static void main(String[] args){
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        for (var p:new ProtocolInfo.DetailsProvider[]{GameProtocols.CLIENTBOUND_TEMPLATE,GameProtocols.SERVERBOUND_TEMPLATE,
             LoginProtocols.CLIENTBOUND_TEMPLATE, LoginProtocols.SERVERBOUND_TEMPLATE,ConfigurationProtocols.CLIENTBOUND_TEMPLATE,ConfigurationProtocols.SERVERBOUND_TEMPLATE}){
             var d=p.details();
             d.listPackets((a,b)->System.out.println(d.id()+" "+d.flow()+" "+a+" "+b));
        }
    }
}
