package com.cdms.service.application.port.out;

import java.util.List;

import tools.jackson.databind.JsonNode;

public interface VietfulProductPort {

  // One page of GET /api/v1/Products; an empty page means there are no more products.
  List<JsonNode> fetchPage(int pageIndex, int pageSize);
}
