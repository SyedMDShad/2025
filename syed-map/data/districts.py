"""The 64 districts as a small asset: districts.py <bgd-ADM2.geojson> <out.json>
geoBoundaries with BBS and OCHA, CC BY 3.0 IGO. Borders are simplified together, so neighbours still fit.
[[name, division number, [ring, ring ...]], ...]; a ring is lon, lat of the first point and then steps, in 0.001 degrees."""
import json, sys
import shapely
from shapely.geometry import shape
NAME = {'Barisal': 'Barishal', 'Bogra': 'Bogura', 'Brahamanbaria': 'Brahmanbaria', 'Chittagong': 'Chattogram', 'Comilla': 'Cumilla', 'Jessore': 'Jashore',
        'Jhalokati': 'Jhalokathi', 'Maulvibazar': 'Moulvibazar', 'Nawabganj': 'Chapainawabganj', 'Netrakona': 'Netrokona'}
DIV = ['Dhaka', 'Chattogram', 'Rajshahi', 'Khulna', 'Barishal', 'Sylhet', 'Rangpur', 'Mymensingh']
IN = {0: 'Dhaka Faridpur Gazipur Gopalganj Kishoreganj Madaripur Manikganj Munshiganj Narayanganj Narsingdi Rajbari Shariatpur Tangail',
      1: "Bandarban Brahmanbaria Chandpur Chattogram Cumilla Cox's_Bazar Feni Khagrachhari Lakshmipur Noakhali Rangamati",
      2: 'Bogura Joypurhat Naogaon Natore Chapainawabganj Pabna Rajshahi Sirajganj',
      3: 'Bagerhat Chuadanga Jashore Jhenaidah Khulna Kushtia Magura Meherpur Narail Satkhira',
      4: 'Barguna Barishal Bhola Jhalokathi Patuakhali Pirojpur', 5: 'Habiganj Moulvibazar Sunamganj Sylhet',
      6: 'Dinajpur Gaibandha Kurigram Lalmonirhat Nilphamari Panchagarh Rangpur Thakurgaon', 7: 'Jamalpur Mymensingh Netrokona Sherpur'}
OF = {n.replace('_', ' '): d for d, s in IN.items() for n in s.split()}
if __name__ == '__main__':
    g = [(NAME.get(f['properties']['shapeName'], f['properties']['shapeName']), shapely.make_valid(shape(f['geometry']))) for f in json.load(open(sys.argv[1]))['features']]
    assert len(g) == 64 and {n for n, _ in g} == set(OF)
    s = shapely.coverage_simplify([shapely.set_precision(x, 0.0001) for _, x in g], 0.006)
    out = []
    for (n, _), p in sorted(zip(g, s), key=lambda a: a[0][0]):
        rings = []
        parts = [q for q in shapely.get_parts(p) if q.geom_type == 'Polygon']
        big = max(q.area for q in parts)
        for q in parts:
            if q.area < 0.0008 and q.area < big: continue
            r, a, b = [], 0, 0
            for x, y in q.exterior.coords[:-1]:
                x, y = round(x * 1000), round(y * 1000)
                if r and (x, y) == (a, b): continue
                r += [x - a, y - b]; a, b = x, y
            if len(r) >= 6: rings.append(r)
        out.append([n, OF[n], rings])
    json.dump(out, open(sys.argv[2], 'w'), separators=(',', ':'), ensure_ascii=False)
    print(len(out), sum(len(r) // 2 for o in out for r in o[2]))
