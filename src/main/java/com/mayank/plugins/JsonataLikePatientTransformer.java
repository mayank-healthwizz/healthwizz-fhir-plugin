package com.mayank.plugins;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.MissingNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import java.util.Iterator;
import java.util.Locale;
import java.util.Optional;

public class JsonataLikePatientTransformer {

    private final ObjectMapper mapper;

    public JsonataLikePatientTransformer() {
        this(new ObjectMapper());
    }

    public JsonataLikePatientTransformer(ObjectMapper mapper) {
        this.mapper = mapper != null ? mapper : new ObjectMapper();
    }

    /**
     * Input shape (FHIR Bundle subset):
     * {
     *   "entry": [ { "resource": { "resourceType": "Patient", ... } }, ... ]
     * }
     *
     * Output shape mirrors the provided JSONata template.
     */
    public JsonNode transformOne(JsonNode input) throws Exception {
        if (input == null || input.isNull()) {
            return NullNode.getInstance();
        }

        JsonNode patient = findFirstPatientResource(input);
        if (patient == null) {
            return NullNode.getInstance();
        }

        ObjectNode out = mapper.createObjectNode();

        // Basic fields
        out.put("Resource Type", text(patient, "resourceType"));
        out.put("Resource Id", text(patient, "id"));

        // Name block (name[0])
        JsonNode name0 = arrayIndex(patient.path("name"), 0);
        out.put("Name Type", name0.path("use").asText(null));
        out.putNull("Name"); // per template

        // $firstName := name[0].given (array join by ",") or scalar
        String firstName = computeFirstName(name0);
        out.put("First Name", nvl(firstName));
        out.put("Middle Initial", firstName != null ? splitPart(firstName, ",", 1) : null);
        out.put("Family Name", name0.path("family").asText(null));
        out.put("Last Name", name0.path("family").asText(null));

        // Sex mapping
        out.put("Sex", mapSex(patient.path("gender").asText(null)));

        // Address block (address[0])
        JsonNode addr0 = arrayIndex(patient.path("address"), 0);
        out.put("Address Type", addr0.path("use").asText(null));
        out.put("Address 1", joinIfArrayElseValue(addr0.path("line"), ", "));
        out.put("Address City", addr0.path("city").asText(null));
        out.put("Address District", addr0.path("district").asText(null));
        out.put("Address State", addr0.path("state").asText(null));
        out.put("Address Postal Code", addr0.path("postalCode").asText(null));
        out.put("Address Country", addr0.path("country").asText(null));

        // DOB
        out.put("DOB", patient.path("birthDate").asText(null));

        // Phones & Email
        JsonNode telecom = patient.path("telecom");
        out.put("Home Phone", firstValueByTelecom(telecom, "phone", "home"));
        out.put("Phone 1", firstValueByTelecom(telecom, "phone", "mobile"));
        out.put("Phone 2", firstValueByTelecom(telecom, "phone", "home"));
        out.put("Email", firstValueByTelecom(telecom, "email", null));

        // Race & Ethnicity (US Core extensions)
        String raceText = readUsCoreTextExtension(patient,
                "http://hl7.org/fhir/us/core/StructureDefinition/us-core-race");
        String ethnicityText = readUsCoreTextExtension(patient,
                "http://hl7.org/fhir/us/core/StructureDefinition/us-core-ethnicity");

        out.put("Race", mapRace(raceText));
        out.put("Ethnicity", nvl(ethnicityText));

        return out;
    }

    // ---------------------- helpers ----------------------

    private JsonNode findFirstPatientResource(JsonNode input) {
        JsonNode entries = input.path("entry");
        if (!entries.isArray()) return null;

        for (JsonNode e : entries) {
            JsonNode res = e.path("resource");
            if (res.isObject() && "Patient".equalsIgnoreCase(res.path("resourceType").asText())) {
                return res;
            }
        }
        return null;
    }

    private static JsonNode arrayIndex(JsonNode arrayNode, int idx) {
        return arrayNode.isArray() && arrayNode.size() > idx ? arrayNode.get(idx) : MissingNode.getInstance();
    }

    private static String text(JsonNode node, String field) {
        return Optional.ofNullable(node.path(field))
                .map(n -> n.isMissingNode() ? null : n.asText(null))
                .orElse(null);
    }

    private static String nvl(String s) { return s == null || s.isEmpty() ? null : s; }

    private static String computeFirstName(JsonNode name0) {
        JsonNode given = name0.path("given");
        if (given.isMissingNode() || given.isNull()) return null;

        if (given.isArray()) {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < given.size(); i++) {
                if (i > 0) sb.append(",");
                sb.append(given.get(i).asText(""));
            }
            String s = sb.toString().trim();
            return s.isEmpty() ? null : s;
        }
        // scalar
        String val = given.asText(null);
        return nvl(val);
    }

    private static String splitPart(String input, String delimiter, int partIndex) {
        if (input == null) return null;
        String[] parts = input.split(delimiter, -1);
        return parts.length > partIndex ? nvl(parts[partIndex].trim()) : null;
    }

    private static String joinIfArrayElseValue(JsonNode node, String sep) {
        if (node.isMissingNode() || node.isNull()) return null;
        if (node.isArray()) {
            StringBuilder sb = new StringBuilder();
            Iterator<JsonNode> it = node.elements();
            int i = 0;
            while (it.hasNext()) {
                if (i++ > 0) sb.append(sep);
                sb.append(it.next().asText(""));
            }
            String s = sb.toString().trim();
            return s.isEmpty() ? null : s;
        }
        String v = node.asText(null);
        return nvl(v);
    }

    private static String firstValueByTelecom(JsonNode telecom, String system, String use) {
        if (!telecom.isArray()) return null;
        for (JsonNode t : telecom) {
            String sys = t.path("system").asText(null);
            String u = t.path("use").asText(null);
            if (equalsIgnoreCase(sys, system) && (use == null || equalsIgnoreCase(u, use))) {
                String v = t.path("value").asText(null);
                if (v != null && !v.isEmpty()) return v;
            }
        }
        return null;
    }

    private static boolean equalsIgnoreCase(String a, String b) {
        return a == null ? b == null : a.equalsIgnoreCase(b);
    }

    private static String mapSex(String gender) {
        if (gender == null) return null;
        String g = gender.toUpperCase(Locale.ROOT);
        if ("FEMALE".equals(g)) return "Female";
        if ("MALE".equals(g)) return "Male";
        return null;
    }

    /**
     * Reads the US Core extension 'text' valueString:
     * extension[url='<extUrl>'].extension[url='text'].valueString
     */
    private static String readUsCoreTextExtension(JsonNode patient, String extUrl) {
        JsonNode exts = patient.path("extension");
        if (!exts.isArray()) return null;

        for (JsonNode ext : exts) {
            if (extUrl.equals(ext.path("url").asText())) {
                JsonNode inner = ext.path("extension");
                if (inner.isArray()) {
                    for (JsonNode in : inner) {
                        if ("text".equals(in.path("url").asText())) {
                            String v = in.path("valueString").asText(null);
                            if (v != null && !v.isEmpty()) return v;
                        }
                    }
                }
            }
        }
        return null;
    }

    private static String mapRace(String raceText) {
        if (raceText == null) return null;
        String r = raceText.toUpperCase(Locale.ROOT).trim();
        switch (r) {
            case "BLACK OR AFRICAN AMERICAN":
                return "African American or Black";
            case "ASIAN":
                return "Asian";
            case "WHITE":
                return "Caucasian or White";
            case "AMERICAN INDIAN OR ALASKA NATIVE":
                return "American Indian";
            case "NATIVE HAWAIIAN OR OTHER PACIFIC ISLANDER":
                return "Pacific Islander";
            case "OTHER RACE":
                return "Other";
            case "UNKNOWN":
                return "Unknown";
            default:
                return null;
        }
    }
}
