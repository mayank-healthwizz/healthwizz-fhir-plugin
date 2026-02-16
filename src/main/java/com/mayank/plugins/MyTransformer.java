package com.mayank.plugins;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.healthwizz.modules.fhir.transform.spi.TransformerContext;
import com.healthwizz.modules.fhir.transform.spi.TransformerPlugin;

public class MyTransformer implements TransformerPlugin {

    @Override
    public String getName() {
        return "MY_TRANSFORMER";
    }

    @Override
    public JsonNode transformOne(JsonNode input, TransformerContext transformerContext) throws Exception {

        JsonataLikePatientTransformer transformer = new JsonataLikePatientTransformer();

        return transformer.transformOne(input);

    }

    @Override
    public ArrayNode transformBatch(ArrayNode inputBatch, TransformerContext ctx) throws Exception {
        // Trivial: call transformOne on each
        for (int i = 0; i < inputBatch.size(); i++) {
            JsonNode r = transformOne(inputBatch.get(i), ctx);
            inputBatch.set(i, r);
        }
        return inputBatch;
    }
}
