package com.ccadro.hubshipper.dto.request;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class BatchPickupScanRequest {
  @NotEmpty(message = "Danh sách mã kiện quét nhận xuất trạm không được để trống")
  @jakarta.validation.constraints.Size(max = 100, message = "Mỗi lần quét tối đa 100 kiện")
  List<
          @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Size(max = 50)
          String>
      itemCodes;

  String packageCondition;
}
