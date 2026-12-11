package com.smartbear.ready.plugin.postman.utils;

import com.eviware.soapui.impl.graphql.GraphQLOperationGroup;
import com.eviware.soapui.impl.graphql.GraphQLRequest;
import com.eviware.soapui.impl.graphql.GraphQLService;
import com.eviware.soapui.impl.wsdl.WsdlProject;
import com.eviware.soapui.impl.wsdl.WsdlProjectFactory;
import com.smartbear.ready.plugin.postman.collection.PostmanCollection;
import com.smartbear.ready.plugin.postman.collection.PostmanCollectionFactory;
import com.smartbear.ready.plugin.postman.collection.Request;

import org.json.JSONObject;
import org.apache.commons.io.FileUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class GraphQLImporterUtilsTest {

    private static final String GRAPHQL_COLLECTION_WITH_ONE_INTERFACE = "/graphql/GraphQL_Collection.postman_collection_v2.0";
    private static final String GRAPHQL_COLLECTION_WITH_TWO_INTERFACES = "/graphql/GraphQL_Collection_2_interfaces.postman_collection_v2.1";
    private final List<String> customerMutationNames = Arrays.asList("addCustomer", "editCustomer");
    private final List<String> customerQueryNames = Arrays.asList("customer", "customers");
    private final List<String> countriesQueryNames = Arrays.asList("country PL", "country UA");
    private WsdlProject project;
    private GraphQLImporterUtils graphQLImporter;

    @BeforeEach
    void setUp() throws Exception {
        project = new WsdlProjectFactory().createNew();
        graphQLImporter = new GraphQLImporterUtils();
    }

    @Test
    void importCollectionWithOneInterface() throws Exception {
        importPostmanCollectionIntoProject(GRAPHQL_COLLECTION_WITH_ONE_INTERFACE);
        GraphQLService service = (GraphQLService) project.getInterfaceList().getFirst();

        assertNotNull(service, "Service is created");
        assertEquals(1, project.getInterfaceCount(), "Project contains one interface");
        serviceContainsTwoOperationGroups(service);
        assertEquals(2, service.getMutationsGroup().getOperationCount(), "Service contains 2 mutations");
        assertEquals(2, service.getQueriesGroup().getOperationCount(), "Service contains 2 queries");

        validateCustomersServiceOperationNames(service);
    }

    @Test
    void variablesAreConvertedToPropertyExpansions() throws Exception {
        importPostmanCollectionIntoProject("/graphql/GraphQL_Collection_variables.postman_collection_v2.0");
        GraphQLService service = (GraphQLService) project.getInterfaceList().getFirst();
        GraphQLRequest request = (GraphQLRequest) service.getQueriesGroup().getOperationByName("customer").getRequestAt(0);

        assertTrue(request.getQuery().contains("customer (id: ${#Project#customerId})"),
                "Variable in query is converted");
        assertTrue(request.getVariables().contains("${#Project#customerId}"),
                "Variable in graphQL variables is converted");
        assertTrue(request.getVariables().contains("${#Project#customerName}"),
                "Second variable in graphQL variables is converted");
        assertTrue(project.hasProperty("customerId"), "Project property customerId is created");
        assertTrue(project.hasProperty("customerName"), "Project property customerName is created");
    }

    @Test
    void queriesWithoutVariablesAreLeftUnchanged() throws Exception {
        importPostmanCollectionIntoProject(GRAPHQL_COLLECTION_WITH_ONE_INTERFACE);

        assertEquals(0, project.getPropertyCount(), "No project properties are created");
    }

    private void serviceContainsTwoOperationGroups(GraphQLService service) {
        assertEquals(2, service.getOperationCount(), "Service contains 2 operation groups");
    }

    private void validateOperationNames(List<String> operationNames, GraphQLOperationGroup operationGroup) {
        operationNames.forEach(operationName ->
                assertTrue(operationGroup.getOperationList().stream().anyMatch(it -> it.getName().equals(operationName)),
                        String.format("Operation name %s matches actual operation name", operationName))
        );
    }

    @Test
    void importCollectionWithTwoInterfaces() throws Exception {
        importPostmanCollectionIntoProject(GRAPHQL_COLLECTION_WITH_TWO_INTERFACES);
        List<GraphQLService> services = project.getInterfaceList()
                .stream()
                .map(GraphQLService.class::cast)
                .toList();

        assertEquals(2, project.getInterfaceCount(), "Project contains 2 interfaces");

        assertEquals(2, services.getFirst().getMutationsGroup().getOperationCount(),
                "First service contains 2 mutations");
        assertEquals(2, services.getFirst().getQueriesGroup().getOperationCount(),
                "First service contains 2 queries");
        serviceContainsTwoOperationGroups(services.get(0));

        assertEquals(2, services.get(1).getQueriesGroup().getOperationCount(),
                "Second service contains 2 queries");
        assertEquals(0, services.get(1).getMutationsGroup().getOperationCount(),
                "Second service has no mutations");
        serviceContainsTwoOperationGroups(services.get(1));

        validateCustomersServiceOperationNames(services.getFirst());
        validateOperationNames(countriesQueryNames, services.get(1).getQueriesGroup());
    }

    private void validateCustomersServiceOperationNames(GraphQLService service) {
        validateOperationNames(customerMutationNames, service.getMutationsGroup());
        validateOperationNames(customerQueryNames, service.getQueriesGroup());
    }

    private void importPostmanCollectionIntoProject(String interfacePath) throws Exception {
        PostmanCollection collectionWithOneInterface = getCollectionFromFile(
                getClass().getResource(interfacePath).getPath()
        );
        List<Request> graphQLRequests = getCollectionRequests(collectionWithOneInterface);

        graphQLRequests.forEach(request -> graphQLImporter.addGraphQLRequest(project, request));
    }

    private PostmanCollection getCollectionFromFile(String collectionFilePath) throws Exception {
        String postmanJson = FileUtils.readFileToString(new File(collectionFilePath), StandardCharsets.UTF_8);
        Object json = new PostmanJsonUtil().parseTrimmedText(postmanJson);
        return PostmanCollectionFactory.getCollection((JSONObject) json);
    }

    private List<Request> getCollectionRequests(PostmanCollection collection) {
        return collection.getRequests().stream()
                .map(request -> {
                    String url = request.getUrl();
                    request = spy(request);
                    when(request.getUrl()).thenReturn(getClass().getResource(url).getPath());
                    return request;
                })
                .collect(Collectors.toList());
    }
}
