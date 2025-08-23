package com.hmall.item.es;

import cn.hutool.json.JSONUtil;
import com.hmall.common.utils.CollUtils;
import com.hmall.item.domain.po.ItemDoc;
import org.apache.http.HttpHost;
import org.elasticsearch.action.admin.indices.delete.DeleteIndexRequest;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestClient;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.client.indices.CreateIndexRequest;
import org.elasticsearch.client.indices.GetIndexRequest;
import org.elasticsearch.common.xcontent.XContentType;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.QueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.SearchHits;
import org.elasticsearch.search.aggregations.AggregationBuilders;
import org.elasticsearch.search.aggregations.Aggregations;
import org.elasticsearch.search.aggregations.bucket.terms.Terms;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightField;
import org.elasticsearch.search.sort.SortOrder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.List;
import java.util.Map;

public class ElasticSearchTest {

    private RestHighLevelClient client;

    @BeforeEach
    void setUp() {
        this.client = new RestHighLevelClient(RestClient.builder(
                HttpHost.create("http://192.168.163.128:9200")
        ));
    }

    @Test
    void testConnect() {
        System.out.println(client);
    }

    @AfterEach
    void tearDown() throws IOException {
        this.client.close();
    }

    // 查询所有
    @Test
    void testMatchAll() throws IOException {
        // 1.创建Request
        SearchRequest request = new SearchRequest("item");
        // 2.组织请求参数
        request.source().query(QueryBuilders.matchAllQuery());
        // 3.发送请求
        SearchResponse response = client.search(request, RequestOptions.DEFAULT);
        System.out.println(response);
        // 4.解析响应
        handleResponse(response);
    }

    // 解析结果(为高亮优化后)
    private void handleResponse(SearchResponse response) {
        SearchHits searchHits = response.getHits();
        // 1.获取总条数
        long total = searchHits.getTotalHits().value;
        System.out.println("共搜索到" + total + "条数据");
        // 2.遍历结果数组
        SearchHit[] hits = searchHits.getHits();
        for (SearchHit hit : hits) {
            // 3.得到_source，也就是原始json文档
            String source = hit.getSourceAsString();
            // 4.反序列化
            ItemDoc item = JSONUtil.toBean(source, ItemDoc.class);
            // 5.获取高亮结果
            Map<String, HighlightField> hfs = hit.getHighlightFields();
            if (CollUtils.isNotEmpty(hfs)) {
                // 5.1.有高亮结果，获取name的高亮结果
                HighlightField hf = hfs.get("name");
                if (hf != null) {
                    // 5.2.获取第一个高亮结果片段，就是商品名称的高亮值
                    String hfName = hf.getFragments()[0].string();
                    item.setName(hfName);
                }
            }
            System.out.println(item);
        }
    }

    // bool查询
    @Test
    void testBoolSearch() throws IOException {
        // 1.创建Request对象
        SearchRequest request = new SearchRequest("item");
        // 2.组建DSL参数'
        request.source().query(
                QueryBuilders.boolQuery()
                        .must(QueryBuilders.matchQuery("name", "脱脂牛奶"))
                        .filter(QueryBuilders.termQuery("brand","德亚"))
                        .filter(QueryBuilders.rangeQuery("price").lt(10000))
        );
        // 3. 发送请求
        SearchResponse response = client.search(request, RequestOptions.DEFAULT);
        // 4. 解析结果
        handleResponse(response);
    }

    // 分页和排序
     @Test
    void testPageAndSort() throws IOException {
        // 模拟分页参数
         int pageNo = 1,pageSize = 5;

         // 创建request对象
         SearchRequest request = new SearchRequest("item");

         // 组织DSL参数
         request.source().query(QueryBuilders.matchAllQuery());
         // 分页
         request.source().from((pageNo - 1) * pageSize).size(pageSize);
         // 排序
         request.source()
                 .sort("price", SortOrder.ASC)
                 .sort("sold", SortOrder.DESC);
         // 发送请求
         SearchResponse response = client.search(request, RequestOptions.DEFAULT);
         handleResponse( response);
     }

     // 高亮
     @Test
     void testHighlight() throws IOException {
         // 1.创建Request
         SearchRequest request = new SearchRequest("item");
         // 2.组织请求参数
         // 2.1.query条件
         request.source().query(QueryBuilders.matchQuery("name", "脱脂牛奶"));
         // 2.2.高亮条件
         request.source().highlighter(
                 SearchSourceBuilder.highlight()
                         .field("name")
                         .preTags("<em>")
                         .postTags("</em>")
         );
         // 3.发送请求
         SearchResponse response = client.search(request, RequestOptions.DEFAULT);
         // 4.解析响应
         handleResponse(response);
     }

     // 聚合
     @Test
     void testAgg() throws IOException {
         // 1.创建Request
         SearchRequest request = new SearchRequest("item");
         // 2.准备请求参数
         BoolQueryBuilder bool = QueryBuilders.boolQuery()
                 .filter(QueryBuilders.termQuery("category", "手机"))
                 .filter(QueryBuilders.rangeQuery("price").gte(300000));
         request.source().query(bool).size(0);
         // 3.聚合参数
         request.source().aggregation(
                 AggregationBuilders.terms("brand_agg").field("brand").size(5)
         );
         // 4.发送请求
         SearchResponse response = client.search(request, RequestOptions.DEFAULT);
         // 5.解析聚合结果
         Aggregations aggregations = response.getAggregations();
         // 5.1.获取品牌聚合
         Terms brandTerms = aggregations.get("brand_agg");
         // 5.2.获取聚合中的桶
         List<? extends Terms.Bucket> buckets = brandTerms.getBuckets();
         // 5.3.遍历桶内数据
         for (Terms.Bucket bucket : buckets) {
             // 5.4.获取桶内key
             String brand = bucket.getKeyAsString();
             System.out.print("brand = " + brand);
             long count = bucket.getDocCount();
             System.out.println("; count = " + count);
         }
     }


}
