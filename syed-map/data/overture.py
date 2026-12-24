"""Fetches the shops and places of Bangladesh from the free Overture Maps list: overture.py <out.parquet>"""
import os
import sys

import pyarrow.dataset as ds
import pyarrow.fs as fs
import pyarrow.parquet as pq

px = os.environ.get("HTTPS_PROXY", "")
s3 = fs.S3FileSystem(anonymous=True, region="us-west-2", **({"proxy_options": px} if px else {}))
root = "overturemaps-us-west-2/release/"
newest = sorted(i.base_name for i in s3.get_file_info(fs.FileSelector(root)))[-1]
d = ds.dataset(f"{root}{newest}/theme=places/type=place/", filesystem=s3, format="parquet")
f = ds.field
t = d.to_table(filter=(f("bbox", "xmin") > 88.0) & (f("bbox", "xmin") < 92.7) & (f("bbox", "ymin") > 20.55) & (f("bbox", "ymin") < 26.65))
pq.write_table(t, sys.argv[1])
print(newest, t.num_rows)
