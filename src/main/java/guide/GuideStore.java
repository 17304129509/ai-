package guide;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.*;
import java.io.IOException;
import java.util.*;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class GuideStore implements ApplicationRunner {
    private static final String CONFIG_ID = "active";
    private final GuideMapper mapper;

    GuideStore(GuideMapper mapper) { this.mapper = mapper; }

    @Override
    @Transactional(rollbackFor = IOException.class)
    public void run(ApplicationArguments args) throws IOException {
        if (mapper.claimMigration() == 0) return;
        boolean legacy = mapper.legacyTableExists() > 0;
        for (JsonNode spot : initial("scenic_spots", legacy)) mapper.insertSpot(Columns.SPOT.row(spot));
        for (JsonNode route : initial("routes", legacy)) {
            ObjectNode fields = route.deepCopy();
            JsonNode stops = fields.remove("spots");
            mapper.insertRoute(Columns.ROUTE.row(fields));
            for (int index = 0; index < stops.size(); index++) {
                mapper.insertStop(route.path("id").asText(), index, stops.get(index).asText());
            }
        }
        for (JsonNode item : initial("knowledge_store", legacy)) mapper.insertKnowledge(Columns.KNOWLEDGE.row(item));
        for (JsonNode profile : initial("avatar_profiles", legacy)) mapper.insertProfile(Columns.PROFILE.row(profile));
        ObjectNode config = (ObjectNode) initial("avatar_config", legacy);
        mapper.insertConfig(Columns.CONFIG.row(config.put("id", CONFIG_ID)));
        for (JsonNode interaction : initial("interaction_logs", legacy)) {
            mapper.insertInteraction(Columns.INTERACTION.row(interaction));
        }
    }

    private JsonNode initial(String name, boolean legacy) throws IOException {
        String value = legacy ? mapper.legacy(name) : null;
        return value == null ? seed(name) : GuideAgent.JSON.readTree(value);
    }

    private JsonNode seed(String name) throws IOException {
        var resource = new ClassPathResource("data/" + name + ".json");
        if (name.equals("interaction_logs") && !resource.exists()) return GuideAgent.JSON.createArrayNode();
        try (var input = resource.getInputStream()) {
            return GuideAgent.JSON.readTree(input);
        }
    }

    @Transactional(readOnly = true)
    public JsonNode read(String name) throws IOException {
        return switch (name) {
            case "scenic_spots" -> array(mapper.spotRows());
            case "routes" -> routes();
            case "knowledge_store" -> array(mapper.knowledgeRows());
            case "avatar_profiles" -> array(mapper.profileRows());
            case "avatar_config" -> config(mapper.configRows().get(0));
            case "interaction_logs" -> array(mapper.interactionRows());
            case "analytics" -> seed(name);
            default -> throw new IllegalArgumentException("Unknown dataset: " + name);
        };
    }

    private ArrayNode routes() throws IOException {
        ArrayNode routes = array(mapper.routeRows());
        for (JsonNode route : routes) {
            ((ObjectNode) route).set("spots", GuideAgent.JSON.valueToTree(mapper.stops(route.path("id").asText())));
        }
        return routes;
    }

    private ArrayNode array(List<String> values) throws IOException {
        ArrayNode result = GuideAgent.JSON.createArrayNode();
        for (String value : values) result.add(GuideAgent.JSON.readTree(value));
        return result;
    }

    private ObjectNode config(String value) throws IOException {
        ObjectNode result = (ObjectNode) GuideAgent.JSON.readTree(value);
        result.remove("id");
        return result;
    }

    @Transactional
    public void addKnowledge(Iterable<? extends JsonNode> items) {
        for (JsonNode item : items) mapper.insertKnowledge(Columns.KNOWLEDGE.row(item));
    }

    @Transactional(rollbackFor = IOException.class)
    public JsonNode updateKnowledge(String id, JsonNode patch) throws IOException {
        String value = mapper.lockKnowledge(id);
        if (value == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "not_found");
        ObjectNode item = (ObjectNode) GuideAgent.JSON.readTree(value);
        for (String field : List.of("title", "content", "area", "category", "keywords")) {
            if (patch.has(field)) item.set(field, patch.get(field));
        }
        mapper.updateKnowledge(Columns.KNOWLEDGE.row(item));
        return item;
    }

    public int deleteKnowledge(String id) { return mapper.deleteKnowledge(id); }

    public void saveConfig(ObjectNode config) { mapper.updateConfig(Columns.CONFIG.row(config)); }

    public void saveInteraction(ObjectNode interaction) {
        mapper.insertInteraction(Columns.INTERACTION.row(interaction));
    }

    @Transactional(rollbackFor = IOException.class)
    public JsonNode saveFeedback(String id, String rating, long time, String comment) throws IOException {
        String value = mapper.lockInteraction(id);
        if (value == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "interaction_not_found");
        ObjectNode item = (ObjectNode) GuideAgent.JSON.readTree(value);
        mapper.updateFeedback(id, rating, time, comment);
        return item.put("feedback", rating).put("feedbackAt", time).put("feedbackComment", comment);
    }

    // Complex display fields stay with the individual row. Core scalar fields use typed columns.
    private enum Columns {
        SPOT(List.of("id", "sourceId", "name", "area", "category", "summary", "tips", "culturalMeaning", "detail", "openInfo", "source"), List.of("duration"), List.of()),
        ROUTE(List.of("id", "title", "theme", "duration", "description"), List.of(), List.of()),
        KNOWLEDGE(List.of("id", "title", "area", "category", "content", "source"), List.of(), List.of()),
        PROFILE(List.of("id", "name", "title", "avatar", "voice", "style", "cssClass", "voiceSlot", "tagline"), List.of(), List.of("rate", "pitch")),
        CONFIG(List.of("id", "profileId", "avatar", "voice", "style"), List.of("updatedAt"), List.of()),
        INTERACTION(List.of("id", "sessionId", "query", "answer", "engine", "emotion", "emotionName", "feedback", "feedbackComment"), List.of("time", "latencyMs", "feedbackAt"), List.of("confidence"));

        private final List<String> text;
        private final List<String> integers;
        private final List<String> decimals;

        Columns(List<String> text, List<String> integers, List<String> decimals) {
            this.text = text;
            this.integers = integers;
            this.decimals = decimals;
        }

        Map<String, Object> row(JsonNode value) {
            ObjectNode details = value.deepCopy();
            Map<String, Object> row = new HashMap<>();
            for (String field : text) {
                JsonNode node = details.remove(field);
                row.put(field, node == null || node.isNull() ? null : node.asText());
            }
            for (String field : integers) {
                JsonNode node = details.remove(field);
                row.put(field, node == null || node.isNull() ? null : node.asLong());
            }
            for (String field : decimals) {
                JsonNode node = details.remove(field);
                row.put(field, node == null || node.isNull() ? null : node.asDouble());
            }
            row.put("details", details.toString());
            return row;
        }
    }
}
