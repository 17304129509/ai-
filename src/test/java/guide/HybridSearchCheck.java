package guide;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public class HybridSearchCheck {
 public static void main(String[] args) throws Exception {
  var shortDoc = GuideAgent.JSON.createObjectNode().put("content", "lotus pond");
  var longDoc = GuideAgent.JSON.createObjectNode().put("content", "lotus pond " + "extra ".repeat(50));
  var titleDoc = GuideAgent.JSON.createObjectNode().put("title", "lotus pond");
  var scores = HybridSearch.bm25("lotus pond", List.of(shortDoc, longDoc, titleDoc));
  check(scores.get(titleDoc) > scores.get(shortDoc), "BM25 title boost");
  check(scores.get(shortDoc) > scores.get(longDoc), "BM25 length normalization");
  AtomicInteger calls = new AtomicInteger();
  var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
  server.createContext("/api/embed", exchange -> {
   calls.incrementAndGet();
   var input = GuideAgent.JSON.readTree(exchange.getRequestBody()).path("input");
   var response = GuideAgent.JSON.createObjectNode();
   var rows = response.putArray("embeddings");
   for(var text:input) {
    boolean semantic = text.asText().contains("semantic");
    rows.addArray().add(semantic?1:0).add(semantic?0:1);
   }
   var bytes=response.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
   exchange.sendResponseHeaders(200,bytes.length);
   exchange.getResponseBody().write(bytes);
   exchange.close();
  });
  server.start();
  var search=new HybridSearch("http://127.0.0.1:"+server.getAddress().getPort(),"test");
  var semantic=GuideAgent.JSON.createObjectNode().put("id","s").put("title","sculpture").put("content","semantic");
  var keyword=GuideAgent.JSON.createObjectNode().put("id","k").put("title","keyword").put("content","other");
  try {
   var result=search.search("semantic keyword",List.of(keyword,semantic));
   check(result.size()==2,"both channels");
   check(result.get(0).path("retrievalMode").asText().equals("hybrid-rrf"),"hybrid mode");
   check(result.stream().anyMatch(d->d.path("vectorScore").asDouble()>.99),"semantic score");
   int before=calls.get();
   search.search("semantic",List.of(keyword,semantic));
   check(calls.get()==before+1,"reuse index");
   semantic.put("content","changed semantic");
   before=calls.get();
   var edited=search.search("semantic",List.of(semantic));
   check(calls.get()==before+2 && edited.size()==1,"update and delete");
   check(search.search("",List.of(semantic)).isEmpty(),"blank");
   check(search.search("query",List.of()).isEmpty(),"empty corpus");
  } finally {server.stop(0);}
  var fallback=search.search("keyword",List.of(keyword));
  check(fallback.size()==1 && fallback.get(0).path("retrievalMode").asText().equals("keyword-fallback"),"fallback");
  System.out.println("PASS: hybrid fusion, semantic recall, vector reuse, update/delete and offline fallback");
 }
 static void check(boolean ok,String message) {if(!ok)throw new AssertionError(message);}
}
