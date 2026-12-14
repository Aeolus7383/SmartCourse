<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from "vue";
import * as echarts from "echarts/core";
import { BarChart, LineChart, PieChart } from "echarts/charts";
import {
  GridComponent,
  TooltipComponent,
  LegendComponent,
} from "echarts/components";
import { CanvasRenderer } from "echarts/renderers";
echarts.use([
  BarChart,
  LineChart,
  PieChart,
  GridComponent,
  TooltipComponent,
  LegendComponent,
  CanvasRenderer,
]);
const props = defineProps<{
  title: string;
  labels: string[];
  values: number[];
  kind?: "bar" | "line" | "pie";
  unit?: string;
}>();
const node = ref<HTMLElement>(),
  table = ref(false);
let chart: echarts.ECharts | undefined, observer: ResizeObserver | undefined;
function draw() {
  if (!node.value || !chart) return;
  const data = props.values.map((v, i) => ({
    name: props.labels[i],
    value: v,
  }));
  chart.setOption(
    {
      color: ["#277964", "#ca8844", "#5a89a3", "#7a72a8", "#9cb563"],
      tooltip: {
        trigger: props.kind === "pie" ? "item" : "axis",
        renderMode: "richText",
      },
      ...(props.kind === "pie"
        ? {
            legend: { bottom: 0 },
            series: [
              {
                type: "pie",
                radius: ["42%", "65%"],
                label: { formatter: "{b} {c}" },
                data,
              },
            ],
          }
        : {
            grid: {
              left: 16,
              right: 16,
              top: 32,
              bottom: 12,
              containLabel: true,
            },
            xAxis: {
              type: "category",
              data: props.labels,
              axisLabel: { hideOverlap: true },
            },
            yAxis: { type: "value", name: props.unit || "", minInterval: 1 },
            series: [
              {
                type: props.kind || "bar",
                data: props.values,
                barMaxWidth: 36,
                smooth: false,
              },
            ],
          }),
    },
    true,
  );
}
onMounted(() => {
  if (node.value) {
    chart = echarts.init(node.value);
    observer = new ResizeObserver(() => chart?.resize());
    observer.observe(node.value);
    draw();
  }
});
watch(() => [props.labels, props.values], draw, { deep: true });
watch(table, async () => {
  await nextTick();
  chart?.resize();
});
onBeforeUnmount(() => {
  observer?.disconnect();
  chart?.dispose();
});
</script>
<template>
  <article class="panel chart">
    <header>
      <h3>{{ title }}</h3>
      <el-button link @click="table = !table">{{
        table ? "图表" : "数据"
      }}</el-button>
    </header>
    <div
      v-show="!table"
      ref="node"
      class="plot"
      role="img"
      :aria-label="
        title + '：' + labels.map((l, i) => l + ' ' + values[i]).join('，')
      "
    ></div>
    <div v-if="table">
      <p v-if="!labels.length">暂无记录</p>
      <dl>
        <template v-for="(l, i) in labels" :key="l"
          ><dt>{{ l }}</dt>
          <dd>{{ values[i] }}{{ unit }}</dd></template
        >
      </dl>
    </div>
  </article>
</template>
