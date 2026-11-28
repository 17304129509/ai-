package guide;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
class HybridSearch {
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final String baseUrl;
    private final String model;
    private Map<String, double[]> index = Map.of();
    private long retryAfter;

    HybridSearch(@Value("${EMBEDDING_BASE_URL:http://127.0.0.1:11434}") String baseUrl,
                 @Value("${EMBEDDING_MODEL:bge-m3}") String model) {
        this.baseUrl = baseUrl.replaceAll("/+$", "");
        this.model = model;
    }

    synchronized List<JsonNode> search(String question, List<JsonNode> docs) {
        if (question.isBlank()) return List.of();
        var lexical = docs.stream().filter(d -> lexical(question, d) > 0)
            .sorted(Comparator.comparingInt((JsonNode d) -> lexical(question, d)).reversed()).limit(12).toList();
        List<JsonNode> semantic = List.of();
        Map<JsonNode, Double> similarities = new HashMap<>();
        String mode = "keyword-fallback";
        if (!docs.isEmpty() && System.currentTimeMillis() >= retryAfter) {
            try {
                refresh(docs);
                double[] query = embed(List.of(question)).get(0);
                for (JsonNode doc : docs) similarities.put(doc, cosine(query, index.get(text(doc))));
                semantic = docs.stream().filter(d -> similarities.get(d) > 0)
                    .sorted(Comparator.comparingDouble((JsonNode d) -> similarities.get(d)).reversed()).limit(12).toList();
                mode = "hybrid-rrf";
            } catch (IOException | RuntimeException e) {
                retryAfter = System.currentTimeMillis() + 30_000;
                System.err.println("Embedding unavailable; keyword fallback: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        Map<JsonNode, Double> fused = new LinkedHashMap<>();
        addRanks(fused, lexical);
        addRanks(fused, semantic);
        String retrievalMode = mode;
        return fused.entrySet().stream().sorted(Map.Entry.<JsonNode, Double>comparingByValue().reversed())
            .limit(4).map(hit -> {
                ObjectNode doc = hit.getKey().deepCopy();
                doc.put("retrievalMode", retrievalMode).put("rrfScore", hit.getValue());
                doc.put("keywordScore", lexical(question, hit.getKey()));
                if (similarities.containsKey(hit.getKey())) doc.put("vectorScore", similarities.get(hit.getKey()));
                return (JsonNode) doc;
            }).toList();
    }

    private void refresh(List<JsonNode> docs) throws IOException, InterruptedException {
        // Publish the next snapshot only after all embeddings succeed. Deleted texts are dropped.
        Map<String, double[]> next = new HashMap<>();
        List<String> missing = docs.stream().map(HybridSearch::text).distinct()
            .filter(t -> !index.containsKey(t)).toList();
        for (int start = 0; start < missing.size(); start += 8) {
            var batch = missing.subList(start, Math.min(start + 8, missing.size()));
            var vectors = embed(batch);
            for (int i = 0; i < batch.size(); i++) next.put(batch.get(i), vectors.get(i));
        }
        for (JsonNode doc : docs) {
            String key = text(doc);
            if (index.containsKey(key)) next.put(key, index.get(key));
        }
        index = Map.copyOf(next);
    }

    private List<double[]> embed(List<String> texts) throws IOException, InterruptedException {
        ObjectNode body = GuideAgent.JSON.createObjectNode().put("model", model);
        body.set("input", GuideAgent.JSON.valueToTree(texts));
        var request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/embed"))
            .timeout(Duration.ofSeconds(120)).header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
        var response = client.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("Embedding HTTP " + response.statusCode());
        JsonNode rows = GuideAgent.JSON.readTree(response.body()).path("embeddings");
        if (!rows.isArray() || rows.size() != texts.size()) throw new IOException("Invalid embedding count");
        List<double[]> result = new ArrayList<>();
        for (JsonNode row : rows) {
            if (!row.isArray() || row.isEmpty()) throw new IOException("Empty embedding");
            double[] vector = new double[row.size()];
            for (int i = 0; i < vector.length; i++) {
                if (!row.get(i).isNumber() || !Double.isFinite(row.get(i).asDouble()))
                    throw new IOException("Invalid embedding value");
                vector[i] = row.get(i).asDouble();
            }
            if (Arrays.stream(vector).map(v -> v * v).sum() == 0) throw new IOException("Zero embedding");
            result.add(vector);
        }
        return result;
    }

    static double cosine(double[] a, double[] b) {
        if (a.length != b.length) throw new IllegalArgumentException("Embedding dimensions differ");
        double dot = 0, aa = 0, bb = 0;
        for (int i = 0; i < a.length; i++) { dot += a[i] * b[i]; aa += a[i] * a[i]; bb += b[i] * b[i]; }
        return dot / (Math.sqrt(aa) * Math.sqrt(bb));
    }

    private static void addRanks(Map<JsonNode, Double> scores, List<JsonNode> ranked) {
        for (int i = 0; i < ranked.size(); i++) scores.merge(ranked.get(i), 1.0 / (60 + i + 1), Double::sum);
    }

    private static String text(JsonNode doc) {
        return doc.path("title").asText() + " " + doc.path("category").asText() + " "
            + doc.path("keywords").toString() + " " + doc.path("content").asText();
    }

    private static int lexical(String query, JsonNode doc) {
        int score = 0;
        String title = doc.path("title").asText().toLowerCase(Locale.ROOT);
        String content = text(doc).toLowerCase(Locale.ROOT);
        for (String part : query.toLowerCase(Locale.ROOT).split("[\\s\\p{P}]+")) {
            for (int i = 0; i + 2 <= part.length(); i++) {
                String token = part.substring(i, i + 2);
                if (content.contains(token)) score++;
                if (title.contains(token)) score += 4;
            }
        }
        return score;
    }
}
