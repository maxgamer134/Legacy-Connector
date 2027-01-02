package legacyconnector.v1_12_2.net.minecraftforge.client.model.pipeline;

/** Anything that can write its vertices into a consumer (a baked quad). */
public interface IVertexProducer {
    void pipe(IVertexConsumer consumer);
}
