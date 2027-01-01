import com.ewoodbury.scarlet.javaapi.Row;
import com.ewoodbury.scarlet.javaapi.Table;
import com.ewoodbury.scarlet.javaapi.parquet.Parquet;
import com.ewoodbury.scarlet.javaapi.sql.Engine;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.Map;

public class ApiGuide1506Nested {
  // A small Parquet file with a struct column p and a list column l,
  // embedded so this example is self-contained. Nested columns arrive
  // through Parquet; the builders have no nested factories.
  static final String NESTED_PARQUET =
      "UEFSMRUAFTwVPCwVBhUAFQYVBgAAAgAAAAYBAQAAAAAAAAACAAAAAAAAAAMAAAAAAAAAGREAGRgIAQAAAAAAAAAZGAgDAAAAAAAAABUAGRYAABkcFggVXhYAAAAVABUgFSAsFQYVABUGFQYAAAQAAAAEAgIACgAAABQAAAAZEQAZGAQKAAAAGRgEFAAAABUAGRYCABkcFrgBFUIWAAAAFQAVJBUkLBUGFQAVBhUGAAAEAAAABAICAAEAAABhAQAAAGIZEQAZGAFhGRgBYhUAGRYCABkcFr4CFUYWAAAAFQAVWBVYLBUIFQAVBhUGAAAGAAAAAgACAQQABgAAAAQDAgECAwUAAAAAAAAABwAAAAAAAAAJAAAAAAAAABkRABkYCAUAAAAAAAAAGRgICQAAAAAAAAAVABkWAgAZHBa8AxV6FgAAABUCGYxIBnNjaGVtYRUGABUEJQIYAmlkADUCGAFwFQQAFQIlAhgBeAAVDCUCGAF5JQBMHAAAADUCGAFsFQIVBkw8AAAANQQYBGxpc3QVAgAVBCUCGAdlbGVtZW50ABYGGRwZTCYIHBUEGSUABhkYAmlkFQAWBhZeFl4mCDw2ACgIAwAAAAAAAAAYCAEAAAAAAAAAAAAWpAEVFBZmFT4AJrgBHBUCGSUABhkoAXABeBUAFgYWQhZCJrgBPDYCKAQUAAAAGAQKAAAAAAAWqAIVFhb6ARUuACa+AhwVDBklAAYZKAFwAXkVABYGFkYWRia+Ajw2AigBYhgBYQAAFqYDFRYWhAMVIgAmvAMcFQQZJQAGGTgBbARsaXN0B2VsZW1lbnQVABYIFnoWeia8Azw2AigICQAAAAAAAAAYCAUAAAAAAAAAAAAW9AQVFha2BBU+ABbgAhYGACgPc2NhcmxldC1wYXJxdWV0GUwcAAAcAAAcAAAcAAAAdgEAAFBBUjE=";

  public static void main(String[] args) throws Exception {
    Path path = Files.createTempFile("nested", ".parquet");
    Files.write(path, Base64.getDecoder().decode(NESTED_PARQUET));

    // scan reads the file's own schema, including the struct and list.
    Table nested = Parquet.scan(path);
    try (Engine engine = Engine.create()) {
      var result =
          engine.sql(
              "select id, p.x, p.y, l[1] as first from nested order by id",
              Map.of("nested", nested));
      for (Row row : result.rows()) {
        System.out.println(Arrays.toString(row.values()));
      }
    }
    Files.deleteIfExists(path);
  }
}
